package com.xh.sqlformat.console;

import com.intellij.execution.filters.Filter;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.ui.JBColor;
import com.xh.sqlformat.core.SqlLexer;
import com.xh.sqlformat.core.SqlToken;

import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 控制台行过滤器：识别 MyBatis / SQL 日志，用 {@link SqlLexer} 分词后给每个 token 上固定颜色。
 *
 * <p>逐行独立判断，不依赖任何跨行状态（IDEA 可能复用/并发调用同一个 Filter 实例，状态机不可靠）。</p>
 */
public final class SqlConsoleFilter implements Filter {

    private static final TextAttributes KEYWORD = attr(0x008000, 0x98C379, Font.BOLD); // 关键字：绿色
    private static final TextAttributes STRING = attr(0xC04000, 0xCE9178, Font.PLAIN); // 字符串：橙色
    private static final TextAttributes NUMBER = attr(0xCC0000, 0xF44336, Font.PLAIN); // 数字：红色
    private static final TextAttributes COMMENT = attr(0x808080, 0x7F7F7F, Font.ITALIC); // 注释：灰色
    private static final TextAttributes PARAM = attr(0x800080, 0xC586C0, Font.BOLD);   // 参数：紫色
    private static final TextAttributes PUNCT = attr(0x333333, 0xD4D4D4, Font.PLAIN);

    private static TextAttributes attr(int lightRgb, int darkRgb, int fontStyle) {
        TextAttributes a = new TextAttributes();
        a.setForegroundColor(new JBColor(new Color(lightRgb), new Color(darkRgb)));
        a.setFontType(fontStyle);
        return a;
    }

    @Override
    public Result applyFilter(String line, int entireTextLength) {
        if (line == null || line.isEmpty()) {
            return null;
        }
        if (!isSqlLogLine(line)) {
            return null;
        }

        List<SqlToken> tokens = SqlLexer.tokenize(line);
        List<ResultItem> items = new ArrayList<>();
        for (SqlToken token : tokens) {
            TextAttributes attributes = attrFor(token.getType());
            if (attributes != null) {
                items.add(new ResultItem(token.getStart(), token.getEnd(), null, attributes));
            }
        }
        return items.isEmpty() ? null : new Result(items);
    }

    /**
     * 逐行判断是否 SQL 日志。识别三类：
     * <ol>
     *   <li>MyBatis 日志前缀 {@code ==>} / {@code <==}</li>
     *   <li>以 SQL 关键字 / 子句开头（SELECT、FROM、WHERE、AND、ORDER BY 等）</li>
     *   <li>以标识符开头且含 {@code =} 赋值（如 {@code meter_info_id = 360015519927092240}）</li>
     * </ol>
     * 同时排除明显的普通日志行（带时间戳/日志级别）。
     */
    static boolean isSqlLogLine(String line) {
        String s = line.trim();
        if (s.isEmpty()) {
            return false;
        }
        String upper = s.toUpperCase(Locale.ROOT);

        // MyBatis 日志前缀：最高优先级
        if (upper.startsWith("==>") || upper.startsWith("<==")) {
            return true;
        }

        // 明显的普通日志行（时间戳 / 日志级别 / 常见框架日志）：不着色
        if (looksLikePlainLog(upper)) {
            return false;
        }

        // 以 SQL 关键字 / 子句开头
        String[] starters = {
                "SELECT", "FROM", "WHERE", "AND", "OR", "NOT", "INSERT", "INTO", "VALUES",
                "UPDATE", "SET", "DELETE", "ORDER", "GROUP", "BY", "HAVING", "LIMIT", "OFFSET",
                "JOIN", "LEFT", "RIGHT", "INNER", "OUTER", "CROSS", "ON", "AS", "DISTINCT",
                "UNION", "ALL", "WITH", "CASE", "WHEN", "THEN", "ELSE", "END", "EXISTS",
                "IN ", "LIKE", "BETWEEN", "IS ", "ASC", "DESC", "NULL", "COUNT", "SUM", "MAX", "MIN"
        };
        for (String starter : starters) {
            if (upper.startsWith(starter)) {
                return true;
            }
        }

        // 列名 = 值 模式（多行 SQL 的条件行，以标识符开头）
        // 例：meter_info_id = 360015519927092240
        if (isColumnAssignment(s)) {
            return true;
        }

        return false;
    }

    /** 排除明显的普通日志行。 */
    private static boolean looksLikePlainLog(String upper) {
        // 时间戳开头 2026-11-27 10:58:44
        if (upper.matches("^\\d{4}-\\d{2}-\\d{2}[ T].*")) {
            return true;
        }
        // 日志级别
        if (upper.contains(" INFO ") || upper.contains(" DEBUG ") || upper.contains(" WARN ")
                || upper.contains(" ERROR ") || upper.startsWith("INFO ") || upper.startsWith("DEBUG ")
                || upper.startsWith("WARN ") || upper.startsWith("ERROR ")) {
            return true;
        }
        // 常见框架日志关键字
        String[] noise = {
                "CLOSING NON TRANSACTIONAL SQLSESSION", "CREATING A NEW SQLSESSION",
                "WAS NOT REGISTERED FOR SYNCHRONIZATION", "JDBC CONNECTION", "HIKARIPOOL",
                "CONNECTING FROM URL", "ACTUAL SQL MIN/MAX", "REGISTERING MAPPER", "BUILDING SQL",
                "DEBUG", "TOMCAT", "SPRING", "BOOT", "JVM", "THONSON"
        };
        for (String n : noise) {
            if (upper.contains(n)) {
                return true;
            }
        }
        return false;
    }

    /** 是否形如 "列名 = 值"（标识符开头，含 = 且右侧非空）。 */
    private static boolean isColumnAssignment(String s) {
        int eq = s.indexOf('=');
        if (eq <= 0 || eq == s.length() - 1) {
            return false;
        }
        String left = s.substring(0, eq).trim();
        if (left.isEmpty()) {
            return false;
        }
        // 左侧必须是标识符（字母/下划线开头，只含字母数字下划线）
        if (!Character.isLetter(left.charAt(0)) && left.charAt(0) != '_') {
            return false;
        }
        for (int i = 0; i < left.length(); i++) {
            char c = left.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '.') {
                return false;
            }
        }
        // 排除赋值左侧是常见英文单词的情况（避免误伤日志）
        String upperLeft = left.toUpperCase(Locale.ROOT);
        String[] nonColumns = {"INFO", "DEBUG", "WARN", "ERROR", "LEVEL", "NAME", "TIME", "DATE", "CLASS", "METHOD", "THREAD"};
        for (String n : nonColumns) {
            if (upperLeft.equals(n)) {
                return false;
            }
        }
        return true;
    }

    private static TextAttributes attrFor(SqlToken.Type type) {
        switch (type) {
            case KEYWORD:
                return KEYWORD;
            case STRING:
                return STRING;
            case NUMBER:
                return NUMBER;
            case COMMENT:
                return COMMENT;
            case PLACEHOLDER:
                return PARAM;
            case PUNCTUATION:
            case OPERATOR:
                return PUNCT;
            default:
                return null; // 标识符用控制台默认色
        }
    }
}
