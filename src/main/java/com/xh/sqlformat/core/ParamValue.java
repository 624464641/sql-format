package com.xh.sqlformat.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** 一个已解析的参数值，负责生成 SQL 字面量。 */
public final class ParamValue {

    public enum Kind { NULL, NUMBER, BOOLEAN, STRING, LIST, RAW }

    private final Kind kind;
    private final String raw;
    private final List<ParamValue> items;
    private final String typeName;

    private ParamValue(Kind kind, String raw, List<ParamValue> items, String typeName) {
        this.kind = kind;
        this.raw = raw == null ? "" : raw;
        this.items = items == null ? Collections.emptyList() : items;
        this.typeName = typeName;
    }

    public static ParamValue of(Kind kind, String raw) {
        return new ParamValue(kind, raw, null, null);
    }

    public static ParamValue of(Kind kind, String raw, String typeName) {
        return new ParamValue(kind, raw, null, typeName);
    }

    public static ParamValue list(List<ParamValue> values) {
        return new ParamValue(Kind.LIST, "", values, null);
    }

    public static ParamValue string(String raw) {
        return of(Kind.STRING, raw);
    }

    public static ParamValue raw(String raw) {
        return of(Kind.RAW, raw);
    }

    public static ParamValue nullValue() {
        return of(Kind.NULL, "NULL");
    }

    public Kind getKind() {
        return kind;
    }

    public String getRaw() {
        return raw;
    }

    public String getTypeName() {
        return typeName;
    }

    public List<ParamValue> getItems() {
        return items;
    }

    /** 生成带引号/转义的 SQL 字面量。 */
    public String toSql() {
        switch (kind) {
            case NULL:
                return "NULL";
            case NUMBER:
            case BOOLEAN:
            case RAW:
                return raw;
            case STRING:
                return "'" + escape(raw) + "'";
            case LIST:
                return items.stream().map(ParamValue::toSql).collect(Collectors.joining(", "));
            default:
                return raw;
        }
    }

    /** ${column} 这类直接替换，不加引号。 */
    public String toRawSql() {
        switch (kind) {
            case NULL:
                return "NULL";
            case LIST:
                return items.stream().map(ParamValue::toRawSql).collect(Collectors.joining(", "));
            default:
                return raw;
        }
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("'", "''");
    }

    @Override
    public String toString() {
        return kind + "(" + raw + ")";
    }

    /** 便于测试构造列表。 */
    public static ParamValue listOf(ParamValue... values) {
        List<ParamValue> list = new ArrayList<>();
        Collections.addAll(list, values);
        return list(list);
    }
}
