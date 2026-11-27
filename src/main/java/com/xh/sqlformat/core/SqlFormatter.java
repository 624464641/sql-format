package com.xh.sqlformat.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** 零依赖 SQL 格式化器：关键字大写、子句换行、缩进、字符串与注释原样保留。 */
public final class SqlFormatter {

    private static final int INDENT_WIDTH = 4;

    private static final Set<String> BREAK_BEFORE = new HashSet<>(Arrays.asList(
            "FROM", "WHERE", "GROUP BY", "ORDER BY", "HAVING", "LIMIT", "OFFSET",
            "UNION", "UNION ALL", "EXCEPT", "INTERSECT", "MINUS", "QUALIFY", "WINDOW",
            "JOIN", "LEFT JOIN", "RIGHT JOIN", "INNER JOIN", "FULL JOIN", "CROSS JOIN",
            "NATURAL JOIN", "LEFT OUTER JOIN", "RIGHT OUTER JOIN", "FULL OUTER JOIN",
            "ON", "SET", "VALUES", "RETURNING", "INSERT INTO", "UPDATE", "DELETE FROM",
            "MERGE INTO", "CREATE TABLE", "ALTER TABLE", "DROP TABLE", "BEGIN", "END",
            "WHEN", "THEN", "ELSE"
    ));

    private static final Set<String> CONDITION_CLAUSES = new HashSet<>(Arrays.asList(
            "WHERE", "HAVING", "ON", "SET"
    ));

    /** 这些主要子句前插入一个空行，让 SQL 分段更清晰；CASE 的 WHEN/THEN 等不加。 */
    private static final Set<String> BLANK_LINE_BEFORE = new HashSet<>(Arrays.asList(
            "FROM", "WHERE", "GROUP BY", "ORDER BY", "HAVING", "LIMIT", "OFFSET",
            "UNION", "UNION ALL", "EXCEPT", "INTERSECT", "MINUS",
            "JOIN", "LEFT JOIN", "RIGHT JOIN", "INNER JOIN", "FULL JOIN", "CROSS JOIN",
            "NATURAL JOIN", "LEFT OUTER JOIN", "RIGHT OUTER JOIN", "FULL OUTER JOIN",
            "SET", "VALUES"
    ));

    private SqlFormatter() {
    }

    public static String format(String sql) {
        return format(sql, true);
    }

    public static String format(String sql, boolean upperCaseKeywords) {
        List<SqlToken> tokens = SqlLexer.tokenize(sql).stream()
                .filter(t -> t.getType() != SqlToken.Type.WHITESPACE)
                .collect(Collectors.toList());
        if (tokens.isEmpty()) {
            return sql.trim();
        }

        StringBuilder sb = new StringBuilder();
        Deque<Boolean> parenStack = new ArrayDeque<>();
        int baseIndent = 0;
        String clause = "";
        SqlToken prev = null;
        Integer pendingBreak = null;
        boolean atLineStart = true;

        for (int i = 0; i < tokens.size(); i++) {
            SqlToken token = tokens.get(i);
            String text = token.getType() == SqlToken.Type.KEYWORD && upperCaseKeywords
                    ? token.getText().toUpperCase(Locale.ROOT)
                    : token.getText();
            String upper = text.toUpperCase(Locale.ROOT);

            // 合并多关键字子句，避免 "GROUP\nBY"
            String[] combined = combine(text, upper, tokens, i);
            text = combined[0];
            upper = combined[1];
            i += Integer.parseInt(combined[2]);
            SqlToken effectivePrev = prev;

            Integer breakIndent = pendingBreak;
            boolean blankLine = false;
            pendingBreak = null;

            if (")".equals(text) && !parenStack.isEmpty()) {
                boolean subquery = parenStack.pop();
                if (subquery) {
                    baseIndent = Math.max(0, baseIndent - 1);
                    breakIndent = baseIndent;
                }
            }

            boolean conditionOperator = ("AND".equals(upper) || "OR".equals(upper))
                    && CONDITION_CLAUSES.contains(clause);
            boolean breakClause = BREAK_BEFORE.contains(upper) || conditionOperator;
            if (breakClause && sb.length() > 0) {
                // AND/OR 与 WHERE 下的条件对齐，其它子句回到基准缩进
                breakIndent = conditionOperator ? baseIndent + 1 : baseIndent;
                // 主要子句前加空行分段（基于当前 token 的合并文本 upper）
                if (!conditionOperator && BLANK_LINE_BEFORE.contains(upper)) {
                    blankLine = true;
                }
            }

            if (breakIndent != null) {
                flushLine(sb, breakIndent, blankLine);
                atLineStart = true;
            }

            boolean space = needSpace(effectivePrev, token, text);
            if (space && !atLineStart && sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(text);
            atLineStart = false;

            if ("(".equals(text)) {
                boolean isSubquery = i + 1 < tokens.size() && isQueryStart(tokens.get(i + 1));
                parenStack.push(isSubquery);
                if (isSubquery) {
                    baseIndent++;
                    pendingBreak = baseIndent;
                }
            }

            if (upper.startsWith("SELECT")) {
                clause = "SELECT";
                pendingBreak = baseIndent + 1;
            } else if ("FROM".equals(upper)) {
                clause = "FROM";
            } else if ("WHERE".equals(upper)) {
                clause = "WHERE";
                pendingBreak = baseIndent + 1;
            } else if ("HAVING".equals(upper)) {
                clause = "HAVING";
                pendingBreak = baseIndent + 1;
            } else if ("ON".equals(upper)) {
                clause = "ON";
                pendingBreak = baseIndent + 1;
            } else if ("SET".equals(upper)) {
                clause = "SET";
                pendingBreak = baseIndent + 1;
            } else if ("VALUES".equals(upper)) {
                clause = "VALUES";
                pendingBreak = baseIndent + 1;
            }

            if (",".equals(text) && "SELECT".equals(clause) && parenStack.isEmpty()) {
                pendingBreak = baseIndent + 1;
            }

            if (token.getType() == SqlToken.Type.COMMENT
                    && (text.startsWith("--") || text.startsWith("#"))) {
                pendingBreak = baseIndent + 1;
            }

            if (";".equals(text)) {
                pendingBreak = baseIndent;
            }

            prev = tokens.get(i);
        }

        return sb.toString().trim();
    }

    /** 返回 {显示文本, 大写文本, 额外消费的 token 数}。 */
    private static String[] combine(String text, String upper, List<SqlToken> tokens, int index) {
        String next = index + 1 < tokens.size() ? tokens.get(index + 1).getText().toUpperCase(Locale.ROOT) : "";
        int consumed = 0;

        if ("GROUP".equals(upper) && "BY".equals(next)
                || "ORDER".equals(upper) && "BY".equals(next)) {
            return new String[]{upper + " BY", upper + " BY", "1"};
        }
        if ("UNION".equals(upper) && "ALL".equals(next)) {
            return new String[]{"UNION ALL", "UNION ALL", "1"};
        }
        if ("INSERT".equals(upper) && "INTO".equals(next)) {
            return new String[]{"INSERT INTO", "INSERT INTO", "1"};
        }
        if ("DELETE".equals(upper) && "FROM".equals(next)) {
            return new String[]{"DELETE FROM", "DELETE FROM", "1"};
        }
        if (("CREATE".equals(upper) || "ALTER".equals(upper) || "DROP".equals(upper)) && "TABLE".equals(next)) {
            return new String[]{upper + " TABLE", upper + " TABLE", "1"};
        }
        if ("SELECT".equals(upper) && ("DISTINCT".equals(next) || "ALL".equals(next))) {
            return new String[]{"SELECT " + next, "SELECT " + next, "1"};
        }
        if (("LEFT".equals(upper) || "RIGHT".equals(upper) || "INNER".equals(upper)
                || "FULL".equals(upper) || "CROSS".equals(upper) || "NATURAL".equals(upper))) {
            if ("JOIN".equals(next)) {
                return new String[]{upper + " JOIN", upper + " JOIN", "1"};
            }
            if ("OUTER".equals(next) && index + 2 < tokens.size()
                    && "JOIN".equals(tokens.get(index + 2).getText().toUpperCase(Locale.ROOT))) {
                return new String[]{upper + " OUTER JOIN", upper + " OUTER JOIN", "2"};
            }
        }
        return new String[]{text, upper, String.valueOf(consumed)};
    }

    private static boolean isQueryStart(SqlToken token) {
        if (token.getType() != SqlToken.Type.KEYWORD) {
            return false;
        }
        String t = token.getText().toUpperCase(Locale.ROOT);
        return "SELECT".equals(t) || "WITH".equals(t);
    }

    private static boolean needSpace(SqlToken prev, SqlToken current, String currentText) {
        if (prev == null) {
            return false;
        }
        if (",".equals(currentText) || ")".equals(currentText) || ";".equals(currentText)
                || ".".equals(currentText) || "::".equals(currentText)) {
            return false;
        }
        String previous = prev.getText();
        if ("(".equals(previous) || ".".equals(previous) || "::".equals(previous)) {
            return false;
        }
        if ("(".equals(currentText)) {
            // 函数调用紧跟左括号；关键字后保留空格
            return prev.getType() != SqlToken.Type.IDENTIFIER;
        }
        return true;
    }

    private static void flushLine(StringBuilder sb, int indent) {
        flushLine(sb, indent, false);
    }

    private static void flushLine(StringBuilder sb, int indent, boolean blankLine) {
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
            sb.append('\n');
        }
        if (blankLine) {
            sb.append('\n');
        }
        for (int i = 0; i < indent * INDENT_WIDTH; i++) {
            sb.append(' ');
        }
    }
}
