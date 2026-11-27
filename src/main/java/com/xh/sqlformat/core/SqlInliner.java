package com.xh.sqlformat.core;

import java.util.ArrayList;
import java.util.List;

/** 把占位符替换成真实参数值，生成可直接执行的 SQL。 */
public final class SqlInliner {

    private SqlInliner() {
    }

    public static final class Result {
        private final String sql;
        private final List<String> warnings;

        public Result(String sql, List<String> warnings) {
            this.sql = sql;
            this.warnings = warnings;
        }

        public String getSql() {
            return sql;
        }

        public List<String> getWarnings() {
            return warnings;
        }
    }

    public static Result inline(String sql, ParamResolver resolver) {
        StringBuilder out = new StringBuilder();
        List<String> warnings = new ArrayList<>();
        int questionIndex = 0;

        for (SqlToken token : SqlLexer.tokenize(sql)) {
            if (token.getType() != SqlToken.Type.PLACEHOLDER) {
                out.append(token.getText());
                continue;
            }

            String placeholder = token.getText();
            if ("?".equals(placeholder)) {
                ParamValue value = resolver.get(questionIndex++);
                if (value == null) {
                    warnings.add("缺少第 " + questionIndex + " 个参数，已保留 ?");
                    out.append(placeholder);
                } else {
                    out.append(value.toSql());
                }
            } else if (placeholder.startsWith("#{") || placeholder.startsWith("${")) {
                String inner = placeholder.substring(2, placeholder.length() - 1);
                int comma = inner.indexOf(',');
                String name = (comma >= 0 ? inner.substring(0, comma) : inner).trim();
                ParamValue value = resolver.get(name);
                if (value == null) {
                    warnings.add("缺少参数 " + name + "，已保留原占位符");
                    out.append(placeholder);
                } else if (placeholder.startsWith("#{")) {
                    out.append(value.toSql());
                } else {
                    out.append(value.toRawSql());
                }
            } else if (placeholder.startsWith(":")) {
                String name = placeholder.substring(1);
                ParamValue value = resolver.get(name);
                if (value == null) {
                    warnings.add("缺少命名参数 :" + name + "，已保留原占位符");
                    out.append(placeholder);
                } else {
                    out.append(value.toSql());
                }
            } else {
                out.append(placeholder);
            }
        }

        return new Result(out.toString(), warnings);
    }
}
