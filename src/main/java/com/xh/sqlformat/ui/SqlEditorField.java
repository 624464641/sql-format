package com.xh.sqlformat.ui;

import com.intellij.openapi.project.Project;
import com.intellij.ui.JBColor;
import com.xh.sqlformat.core.SqlLexer;
import com.xh.sqlformat.core.SqlToken;

import javax.swing.JComponent;
import javax.swing.JTextPane;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Color;
import java.awt.Font;
import java.util.List;

/**
 * 带 SQL 语法高亮的多行文本组件。
 * <p>
 * 用 JTextPane + StyledDocument 自己按 token 着色，不依赖 IDEA 的 markup / 语言服务，
 * 也不依赖配色方案是否注册过 key，所以高亮任何主题下都一定可见。
 * 对外保留原 EditorTextField 的方法签名，调用方无需改动。
 */
public class SqlEditorField extends JTextPane {

    private static final String FONT_FAMILY = "Monospaced";
    private static final int FONT_SIZE = 13;

    private static final AttributeSet STYLE_KEYWORD = style(
            new JBColor(new Color(0x008000), new Color(0x98C379)), true, false); // 关键字：绿色
    private static final AttributeSet STYLE_STRING = style(
            new JBColor(new Color(0xC04000), new Color(0xCE9178)), false, false); // 字符串：橙色
    private static final AttributeSet STYLE_NUMBER = style(
            new JBColor(new Color(0xCC0000), new Color(0xF44336)), false, false); // 数字：红色
    private static final AttributeSet STYLE_COMMENT = style(
            new JBColor(new Color(0x808080), new Color(0x7F7F7F)), false, true); // 注释：灰色
    private static final AttributeSet STYLE_PARAM = style(
            new JBColor(new Color(0x800080), new Color(0xC586C0)), true, false);   // 参数：紫色

    private boolean viewer;

    public SqlEditorField(Project project, String text) {
        setFont(new Font(FONT_FAMILY, Font.PLAIN, FONT_SIZE));
        setBackground(JBColor.background());
        setForeground(JBColor.foreground());
        setCaretColor(JBColor.foreground());
        setEditable(true);
        if (text != null && !text.isEmpty()) {
            setText(text);
        }
    }

    @Override
    public void setText(String text) {
        StyledDocument doc = getStyledDocument();
        try {
            doc.remove(0, doc.getLength());
            if (text == null || text.isEmpty()) {
                return;
            }
            List<SqlToken> tokens = SqlLexer.tokenize(text);
            for (SqlToken token : tokens) {
                doc.insertString(doc.getLength(), token.getText(), styleFor(token.getType()));
            }
        } catch (BadLocationException ignored) {
            try {
                doc.insertString(doc.getLength(), text == null ? "" : text, null);
            } catch (BadLocationException ignored2) {
                // 不应发生
            }
        }
    }

    /** 只读模式（用于结果展示区）。 */
    public void setViewer(boolean viewer) {
        this.viewer = viewer;
        setEditable(!viewer);
    }

    public boolean isViewer() {
        return viewer;
    }

    /** 保留原对话框复制快捷键使用的方法签名。 */
    public JComponent asComponent() {
        return this;
    }

    private static AttributeSet styleFor(SqlToken.Type type) {
        switch (type) {
            case KEYWORD:
                return STYLE_KEYWORD;
            case STRING:
                return STYLE_STRING;
            case NUMBER:
                return STYLE_NUMBER;
            case COMMENT:
                return STYLE_COMMENT;
            case PLACEHOLDER:
                return STYLE_PARAM;
            default:
                return null; // 标识符 / 操作符 / 标点：用组件默认前景色
        }
    }

    private static AttributeSet style(Color fg, boolean bold, boolean italic) {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, fg);
        StyleConstants.setBold(attrs, bold);
        StyleConstants.setItalic(attrs, italic);
        StyleConstants.setFontFamily(attrs, FONT_FAMILY);
        StyleConstants.setFontSize(attrs, FONT_SIZE);
        return attrs;
    }
}
