package com.xh.sqlformat.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 轻量 SQL 词法分析器：不依赖任何第三方库，也不依赖 IDEA 的 SQL 插件。
 * 字符串字面量、注释中的占位符会被整体保护，不会被后续参数替换误伤。
 */
public final class SqlLexer {

    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "VALUE", "UPDATE", "SET",
            "DELETE", "REPLACE", "TRUNCATE", "CREATE", "ALTER", "DROP", "TABLE", "VIEW",
            "INDEX", "DATABASE", "SCHEMA", "PRIMARY", "KEY", "FOREIGN", "REFERENCES",
            "UNIQUE", "CHECK", "CONSTRAINT", "DEFAULT", "AUTO_INCREMENT", "NULL", "NOT",
            "IS", "AND", "OR", "XOR", "IN", "EXISTS", "LIKE", "REGEXP", "RLIKE", "BETWEEN",
            "CASE", "WHEN", "THEN", "ELSE", "END", "AS", "DISTINCT", "ALL", "UNION",
            "EXCEPT", "INTERSECT", "MINUS", "JOIN", "INNER", "LEFT", "RIGHT", "FULL",
            "OUTER", "CROSS", "NATURAL", "ON", "USING", "GROUP", "BY", "ORDER", "HAVING",
            "LIMIT", "OFFSET", "ASC", "DESC", "WITH", "RECURSIVE", "OVER", "PARTITION",
            "ROWS", "RANGE", "PRECEDING", "FOLLOWING", "CURRENT", "ROW", "UNBOUNDED",
            "INTERVAL", "CAST", "CONVERT", "COLLATE", "CHARACTER", "TRUE", "FALSE", "IF",
            "ELSEIF", "LOOP", "WHILE", "RETURN", "DECLARE", "BEGIN", "PROCEDURE",
            "FUNCTION", "TRIGGER", "GRANT", "REVOKE", "COMMIT", "ROLLBACK", "TRANSACTION",
            "LOCK", "UNLOCK", "SHOW", "DESCRIBE", "EXPLAIN", "USE", "CALL", "DUPLICATE",
            "RETURNING", "WINDOW", "QUALIFY", "TOP", "FIRST", "NEXT", "ONLY", "TO", "FOR",
            "OF", "OUT", "INOUT", "TEMPORARY", "CASCADE", "RESTRICT", "MODIFY", "CHANGE",
            "ADD", "COLUMN", "RENAME", "COMMENT", "ENGINE", "CHARSET", "ROLLUP", "CUBE",
            "GROUPING", "SETS", "LATERAL", "CONNECT", "START", "PRIOR", "MATCHED", "MERGE"
    ));

    private static final String[] OPERATORS = {
            "<=>", "->>", "!=", "<>", ">=", "<=", ":=", "||", "&&", "<<", ">>", "::", "->",
            "+", "-", "*", "/", "%", "=", "<", ">", "!", "&", "|", "^", "~"
    };

    private SqlLexer() {
    }

    public static List<SqlToken> tokenize(String sql) {
        List<SqlToken> tokens = new ArrayList<>();
        int i = 0;
        int n = sql.length();
        while (i < n) {
            char c = sql.charAt(i);

            if (Character.isWhitespace(c)) {
                int start = i++;
                while (i < n && Character.isWhitespace(sql.charAt(i))) {
                    i++;
                }
                add(tokens, sql, SqlToken.Type.WHITESPACE, start, i);
                continue;
            }

            // MyBatis #{...} / ${...}
            if ((c == '#' || c == '$') && i + 1 < n && sql.charAt(i + 1) == '{') {
                int start = i;
                i += 2;
                while (i < n && sql.charAt(i) != '}') {
                    i++;
                }
                if (i < n) {
                    i++;
                }
                add(tokens, sql, SqlToken.Type.PLACEHOLDER, start, i);
                continue;
            }

            // JDBC ?
            if (c == '?') {
                add(tokens, sql, SqlToken.Type.PLACEHOLDER, i, i + 1);
                i++;
                continue;
            }

            // 命名参数 :name（: 后必须是标识符起始字符，:: 转换不算）
            if (c == ':' && i + 1 < n && isIdentStart(sql.charAt(i + 1))) {
                int start = i++;
                while (i < n && isIdentPart(sql.charAt(i))) {
                    i++;
                }
                add(tokens, sql, SqlToken.Type.PLACEHOLDER, start, i);
                continue;
            }

            // -- / # 行注释
            if ((c == '-' && i + 1 < n && sql.charAt(i + 1) == '-') || c == '#') {
                int start = i;
                while (i < n && sql.charAt(i) != '\n' && sql.charAt(i) != '\r') {
                    i++;
                }
                add(tokens, sql, SqlToken.Type.COMMENT, start, i);
                continue;
            }

            // /* */ 块注释
            if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                int start = i;
                i += 2;
                while (i + 1 < n && !(sql.charAt(i) == '*' && sql.charAt(i + 1) == '/')) {
                    i++;
                }
                i = Math.min(n, i + 2);
                add(tokens, sql, SqlToken.Type.COMMENT, start, i);
                continue;
            }

            // 字符串字面量：'' 和 \' 转义
            if (c == '\'') {
                int start = i++;
                while (i < n) {
                    char ch = sql.charAt(i);
                    if (ch == '\\' && i + 1 < n) {
                        i += 2;
                    } else if (ch == '\'') {
                        if (i + 1 < n && sql.charAt(i + 1) == '\'') {
                            i += 2;
                        } else {
                            i++;
                            break;
                        }
                    } else {
                        i++;
                    }
                }
                add(tokens, sql, SqlToken.Type.STRING, start, i);
                continue;
            }

            // 反引号 / 双引号标识符
            if (c == '`' || c == '"') {
                int start = i++;
                while (i < n) {
                    char ch = sql.charAt(i);
                    if (ch == '\\' && i + 1 < n) {
                        i += 2;
                    } else if (ch == c) {
                        if (i + 1 < n && sql.charAt(i + 1) == c) {
                            i += 2;
                        } else {
                            i++;
                            break;
                        }
                    } else {
                        i++;
                    }
                }
                add(tokens, sql, SqlToken.Type.STRING, start, i);
                continue;
            }

            // 数字
            if (Character.isDigit(c) || (c == '.' && i + 1 < n && Character.isDigit(sql.charAt(i + 1)))) {
                int start = i;
                if (c == '0' && i + 2 < n && (sql.charAt(i + 1) == 'x' || sql.charAt(i + 1) == 'X')) {
                    i += 2;
                    while (i < n && isHex(sql.charAt(i))) {
                        i++;
                    }
                } else {
                    while (i < n && Character.isDigit(sql.charAt(i))) {
                        i++;
                    }
                    if (i < n && sql.charAt(i) == '.') {
                        i++;
                        while (i < n && Character.isDigit(sql.charAt(i))) {
                            i++;
                        }
                    }
                    if (i < n && (sql.charAt(i) == 'e' || sql.charAt(i) == 'E')) {
                        int save = i;
                        i++;
                        if (i < n && (sql.charAt(i) == '+' || sql.charAt(i) == '-')) {
                            i++;
                        }
                        if (i < n && Character.isDigit(sql.charAt(i))) {
                            while (i < n && Character.isDigit(sql.charAt(i))) {
                                i++;
                            }
                        } else {
                            i = save;
                        }
                    }
                }
                add(tokens, sql, SqlToken.Type.NUMBER, start, i);
                continue;
            }

            // 标识符 / 关键字
            if (isIdentStart(c)) {
                int start = i++;
                while (i < n && isIdentPart(sql.charAt(i))) {
                    i++;
                }
                String text = sql.substring(start, i);
                SqlToken.Type type = KEYWORDS.contains(text.toUpperCase(Locale.ROOT))
                        ? SqlToken.Type.KEYWORD : SqlToken.Type.IDENTIFIER;
                add(tokens, sql, type, start, i);
                continue;
            }

            // 多字符操作符
            String op = null;
            for (String candidate : OPERATORS) {
                if (sql.startsWith(candidate, i)) {
                    op = candidate;
                    break;
                }
            }
            if (op != null) {
                add(tokens, sql, SqlToken.Type.OPERATOR, i, i + op.length());
                i += op.length();
                continue;
            }

            // 标点
            if (c == ',' || c == '(' || c == ')' || c == ';' || c == '.') {
                add(tokens, sql, SqlToken.Type.PUNCTUATION, i, i + 1);
                i++;
                continue;
            }

            add(tokens, sql, SqlToken.Type.OPERATOR, i, i + 1);
            i++;
        }
        return tokens;
    }

    private static void add(List<SqlToken> tokens, String sql, SqlToken.Type type, int start, int end) {
        tokens.add(new SqlToken(type, sql.substring(start, end), start, end));
    }

    private static boolean isIdentStart(char c) {
        return Character.isLetter(c) || c == '_' || c == '$' || c == '@' || c == '#' || c > 127;
    }

    private static boolean isIdentPart(char c) {
        return isIdentStart(c) || Character.isDigit(c);
    }

    private static boolean isHex(char c) {
        return Character.isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }
}
