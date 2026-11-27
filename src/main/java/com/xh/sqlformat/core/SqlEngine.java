package com.xh.sqlformat.core;

import java.util.ArrayList;
import java.util.List;

/** 一站式入口：识别输入形态 → 拼接参数 → 格式化 SQL。 */
public final class SqlEngine {

    private SqlEngine() {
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

        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }
    }

    /**
     * @param input      原始 SQL / MyBatis 日志 / 含占位符的 SQL
     * @param paramsText 参数文本；为空时自动使用 MyBatis 日志中的 Parameters 行
     */
    public static Result process(String input, String paramsText) {
        String source = input == null ? "" : input;
        String prepared = MyBatisLogParser.extractPrepared(source);
        String logParams = MyBatisLogParser.extractParameters(source);
        String resolvedParams = paramsText == null || paramsText.trim().isEmpty() ? logParams : paramsText;

        String sql = prepared != null ? prepared : source;
        ParamResolver resolver = ParamResolver.parse(resolvedParams);
        SqlInliner.Result inlined = SqlInliner.inline(sql, resolver);
        String formatted = SqlFormatter.format(inlined.getSql(), true);

        List<String> warnings = new ArrayList<>(inlined.getWarnings());
        if (resolver.isEmpty() && containsPlaceholder(sql)) {
            warnings.add("未解析到任何参数值，占位符保持原样");
        }
        return new Result(formatted, warnings);
    }

    private static boolean containsPlaceholder(String sql) {
        for (SqlToken token : SqlLexer.tokenize(sql)) {
            if (token.getType() == SqlToken.Type.PLACEHOLDER) {
                return true;
            }
        }
        return false;
    }
}
