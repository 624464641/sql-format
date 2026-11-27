package com.xh.sqlformat.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 解析 MyBatis 日志中的 Preparing / Parameters 两行。 */
public final class MyBatisLogParser {

    private static final Pattern PREPARING = Pattern.compile("(?im)^.*?Preparing:\\s*(.*)$");
    private static final Pattern PARAMETERS = Pattern.compile("(?im)^.*?Parameters:\\s*(.*)$");

    private MyBatisLogParser() {
    }

    public static String extractPrepared(String text) {
        if (text == null) {
            return null;


        }
        Matcher matcher = PREPARING.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    public static String extractParameters(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = PARAMETERS.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    public static boolean looksLikeLog(String text) {
        return extractPrepared(text) != null;
    }
}
