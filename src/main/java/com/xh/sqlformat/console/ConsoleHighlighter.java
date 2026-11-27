package com.xh.sqlformat.console;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.EditorFactory;
import com.intellij.openapi.editor.EditorKind;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.editor.event.EditorFactoryEvent;
import com.intellij.openapi.editor.event.EditorFactoryListener;
import com.intellij.openapi.editor.markup.HighlighterLayer;
import com.intellij.openapi.editor.markup.HighlighterTargetArea;
import com.intellij.openapi.editor.markup.MarkupModel;
import com.intellij.openapi.editor.markup.RangeHighlighter;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.openapi.util.Key;
import com.intellij.ui.JBColor;
import com.xh.sqlformat.core.SqlLexer;
import com.xh.sqlformat.core.SqlToken;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 控制台编辑器实时 SQL 着色 + MyBatis 日志标签换行规范化。
 *
 * <p>监听所有 CONSOLE 类型的编辑器（Spring Boot / Run 控制台都是这种）。
 * 每当有新日志追加：</p>
 * <ol>
 *   <li>把 {@code ==> Preparing:} / {@code ==> Parameters:} 等标签独立成一行，
 *       标签与 SQL 正文之间换行，但 <b>不动 SQL 正文内部已有的行结构</b>；</li>
 *   <li>用 MarkupModel 给 SQL 片段上固定颜色。</li>
 * </ol>
 *
 * <p>不依赖 ConsoleFilterProvider，能绕过过滤器不生效的环境。</p>
 */
@Service(Service.Level.APP)
public final class ConsoleHighlighter implements EditorFactoryListener {

    private static final Logger LOG = Logger.getInstance(ConsoleHighlighter.class);

    private static final TextAttributes KEYWORD = attr(0x008000, 0x98C379, Font.BOLD); // 关键字：绿色
    private static final TextAttributes STRING = attr(0xC04000, 0xCE9178, Font.PLAIN); // 字符串：橙色
    private static final TextAttributes NUMBER = attr(0xCC0000, 0xF44336, Font.PLAIN); // 数字：红色
    private static final TextAttributes PARAM = attr(0x800080, 0xC586C0, Font.BOLD);   // 参数：紫色

    /**
     * {@code ==> Preparing:SELECT} → 在 SQL 第一个非空白字符前插入换行。
     * 用 [ \t] 而不是 \s，避免把已经存在的换行也算进去而重复插空行。
     */
    /**
     * MyBatis 箭头有多种打印形式：{@code ==>}、{@code <==}、{@code <=>}，
     * 部分日志实现会打成 {@code = = >} / {@code < = >}（字符之间带空格），这里统一兼容。
     */
    private static final String ARROW = "(?:<[ \\t]*=[ \\t]*[=>]|=[ \\t]*=[ \\t]*>|=[ \\t]*>)";

    private static final Pattern PREPARING_SQL =
            Pattern.compile("(" + ARROW + "[ \\t]*Preparing[ \\t]*:)[ \\t]*(\\S)", Pattern.CASE_INSENSITIVE);

    /**
     * SQL 正文末尾粘着 MyBatis 标签（如 {@code ... != '' ==> Parameters: 251 (Long)}）
     * → 把标签前的空白整体替换为换行。同时覆盖 {@code <== Total} / {@code <=> Columns}。
     * 注意箭头前可能是零空格（如 {@code h.start_time==> Parameters}），用 [ \t]*。
     */
    private static final Pattern INLINE_LABEL =
            Pattern.compile("([^\\s<>=])([ \\t]*)(" + ARROW + "[ \\t]*(?:Preparing|Parameters|Total|Columns)[ \\t]*:)",
                    Pattern.CASE_INSENSITIVE);

    private static final com.intellij.openapi.util.Key<Boolean> OUR_MARK =
            Key.create("XH_SQL_CONSOLE_HIGHLIGHT");

    private static final Key<Boolean> HOOKED = Key.create("XH_SQL_CONSOLE_HOOKED");

    /** 已调度但尚未执行的刷新，合并高频 documentChanged，避免反复全量扫描。 */
    private final Set<Document> pending = ConcurrentHashMap.newKeySet();

    private volatile boolean installed;

    public static ConsoleHighlighter getInstance() {
        return ApplicationManager.getApplication().getService(ConsoleHighlighter.class);
    }

    private static TextAttributes attr(int lightRgb, int darkRgb, int fontStyle) {
        TextAttributes a = new TextAttributes();
        a.setForegroundColor(new JBColor(new Color(lightRgb), new Color(darkRgb)));
        a.setFontType(fontStyle);
        return a;
    }

    /** 由启动时调用，挂上编辑器创建监听（幂等）。 */
    public void install() {
        if (installed) {
            return;
        }
        synchronized (this) {
            if (installed) {
                return;
            }
            EditorFactory.getInstance().addEditorFactoryListener(this, () -> { });
            // 插件可能在控制台已经打开后才装上，补挂一次现存编辑器
            for (Editor editor : EditorFactory.getInstance().getAllEditors()) {
                if (editor.getEditorKind() == EditorKind.CONSOLE) {
                    hook(editor);
                }
            }
            installed = true;
        }
    }

    @Override
    public void editorCreated(@NotNull EditorFactoryEvent event) {
        Editor editor = event.getEditor();
        if (editor.getEditorKind() == EditorKind.CONSOLE) {
            hook(editor);
        }
    }

    private void hook(Editor editor) {
        if (Boolean.TRUE.equals(editor.getUserData(HOOKED))) {
            return;
        }
        editor.putUserData(HOOKED, Boolean.TRUE);
        editor.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void documentChanged(@NotNull DocumentEvent e) {
                schedule(editor);
            }
        });
        schedule(editor);
    }

    /** 合并连续变更：同一文档在本次事件循环里只处理一次。 */
    private void schedule(Editor editor) {
        if (editor.isDisposed()) {
            return;
        }
        Document doc = editor.getDocument();
        if (!pending.add(doc)) {
            return;
        }
        ApplicationManager.getApplication().invokeLater(() -> {
            pending.remove(doc);
            if (editor.isDisposed()) {
                return;
            }
            // 1) 先规范化文本（只插入标签换行），这是写操作
            try {
                ApplicationManager.getApplication().runWriteAction(() -> normalize(doc));
            } catch (Throwable t) {
                LOG.warn("XH SQL: normalize console document failed", t);
            }
            // 2) 再按新文本上色
            if (!editor.isDisposed()) {
                apply(editor);
            }
        });
    }

    /**
     * 计算需要被替换成换行的空白区间 [start, end)。
     * 抽成纯函数便于验证。
     */
    public static List<int[]> computeReplacements(String text) {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }
        List<int[]> ranges = new ArrayList<>();

        Matcher m1 = PREPARING_SQL.matcher(text);
        while (m1.find()) {
            ranges.add(new int[]{m1.end(1), m1.start(2)}); // 冒号后的空白
        }

        Matcher m2 = INLINE_LABEL.matcher(text);
        while (m2.find()) {
            ranges.add(new int[]{m2.end(1), m2.start(3)}); // SQL 与标签之间的空白
        }

        Collections.sort(ranges, (a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> unique = new ArrayList<>();
        int lastStart = -1;
        for (int[] r : ranges) {
            if (r[0] != lastStart) {
                unique.add(r);
                lastStart = r[0];
            }
        }
        return unique;
    }

    /** 兼容旧调用：返回每个替换区间的起点。 */
    public static List<Integer> computeInsertOffsets(String text) {
        List<Integer> offsets = new ArrayList<>();
        for (int[] r : computeReplacements(text)) {
            offsets.add(r[0]);
        }
        return offsets;
    }

    /** 纯文本版本的换行规范化，便于单测。 */
    public static String normalizeText(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        List<int[]> ranges = computeReplacements(text);
        if (ranges.isEmpty()) {
            return text;
        }
        StringBuilder sb = new StringBuilder(text.length() + ranges.size());
        int prev = 0;
        for (int[] r : ranges) {
            sb.append(text, prev, r[0]).append('\n');
            prev = r[1];
        }
        sb.append(text, prev, text.length());
        return sb.toString();
    }

    /**
     * 直接在控制台 Document 上插入换行，把标签和 SQL 拆开。
     * 只有文本真的变化时才 replaceString，避免自己触发的 documentChanged 造成循环。
     */
    private static void normalize(Document doc) {
        String oldText = doc.getText();
        String newText = normalizeText(oldText);
        if (newText.equals(oldText)) {
            return;
        }
        doc.replaceString(0, doc.getTextLength(), newText);
    }

    /** 按当前文本给 SQL 片段上色。 */
    private static synchronized void apply(Editor editor) {
        if (editor.isDisposed()) {
            return;
        }
        MarkupModel markup = editor.getMarkupModel();

        // 清掉我们自己之前加的高亮（不动 IDEA 的超链接等）
        for (RangeHighlighter h : markup.getAllHighlighters()) {
            if (Boolean.TRUE.equals(h.getUserData(OUR_MARK))) {
                markup.removeHighlighter(h);
            }
        }

        String text = editor.getDocument().getText();
        String[] lines = text.split("\n", -1);
        int offset = 0;
        for (String line : lines) {
            if (SqlConsoleFilter.isSqlLogLine(line)) {
                List<SqlToken> tokens = SqlLexer.tokenize(line);
                for (SqlToken token : tokens) {
                    TextAttributes a = attrFor(token.getType());
                    if (a != null) {
                        RangeHighlighter h = markup.addRangeHighlighter(
                                offset + token.getStart(), offset + token.getEnd(),
                                HighlighterLayer.SYNTAX + 1, a,
                                HighlighterTargetArea.EXACT_RANGE);
                        h.putUserData(OUR_MARK, Boolean.TRUE);
                    }
                }
            }
            offset += line.length() + 1; // +1 for \n
        }
    }

    private static TextAttributes attrFor(SqlToken.Type type) {
        switch (type) {
            case KEYWORD:
                return KEYWORD;
            case STRING:
                return STRING;
            case NUMBER:
                return NUMBER;
            case PLACEHOLDER:
                return PARAM;
            default:
                return null;
        }
    }
}
