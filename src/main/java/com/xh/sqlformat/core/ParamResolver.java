package com.xh.sqlformat.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 参数解析器，支持多种输入：
 * <ul>
 *   <li>JSON 对象 {"id": 1, "name": "张三"} / JSON 数组 [1, "张三"]</li>
 *   <li>MyBatis 日志参数片段：1(Long), 张三(String), null</li>
 *   <li>键值行：id=1\nname=张三</li>
 *   <li>逗号/换行分隔的值列表：1, 张三, null</li>
 * </ul>
 */
public final class ParamResolver {

    private final Map<String, ParamValue> byName = new LinkedHashMap<>();
    private final List<ParamValue> byIndex = new ArrayList<>();

    private ParamResolver() {
    }

    public static ParamResolver parse(String input) {
        ParamResolver resolver = new ParamResolver();
        String text = input == null ? "" : input.trim();
        if (text.isEmpty()) {
            return resolver;
        }

        if (text.startsWith("{") && text.endsWith("}")) {
            Object parsed = new JsonParser(text).parseValue();
            if (parsed instanceof Map) {
                flatten((Map<?, ?>) parsed, "", resolver.byName);
            }
            return resolver;
        }
        if (text.startsWith("[") && text.endsWith("]")) {
            Object parsed = new JsonParser(text).parseValue();
            if (parsed instanceof List) {
                for (Object item : (List<?>) parsed) {
                    resolver.byIndex.add(toParamValue(item));
                }
            }
            return resolver;
        }

        int pos = text.toLowerCase(Locale.ROOT).lastIndexOf("parameters:");
        if (pos >= 0) {
            String values = text.substring(pos + "parameters:".length()).trim();
            int lineEnd = values.indexOf('\n');
            if (lineEnd >= 0) {
                values = values.substring(0, lineEnd).trim();
            }
            for (String part : splitTopLevel(values, ',')) {
                resolver.byIndex.add(valueFromText(part, null));
            }
            return resolver;
        }

        String[] lines = text.split("\\R");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int eq = trimmed.indexOf('=');
            if (eq > 0) {
                String key = trimmed.substring(0, eq).trim();
                String value = trimmed.substring(eq + 1).trim();
                resolver.byName.put(key, valueFromText(value, null));
            } else {
                for (String part : splitTopLevel(trimmed, ',')) {
                    resolver.byIndex.add(valueFromText(part, null));
                }
            }
        }
        return resolver;
    }

    public ParamValue get(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        ParamValue exact = byName.get(name);
        if (exact != null) {
            return exact;
        }
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            ParamValue simple = byName.get(name.substring(dot + 1));
            if (simple != null) {
                return simple;
            }
        }
        for (Map.Entry<String, ParamValue> entry : byName.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public ParamValue get(int index) {
        return index >= 0 && index < byIndex.size() ? byIndex.get(index) : null;
    }

    public boolean isEmpty() {
        return byName.isEmpty() && byIndex.isEmpty();
    }

    private static void flatten(Map<?, ?> map, String prefix, Map<String, ParamValue> target) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String key = String.valueOf(entry.getKey());
            String fullKey = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();
            if (value instanceof Map) {
                flatten((Map<?, ?>) value, fullKey, target);
            } else {
                target.put(fullKey, toParamValue(value));
            }
        }
    }

    private static ParamValue toParamValue(Object value) {
        if (value == null) {
            return ParamValue.nullValue();
        }
        if (value instanceof Boolean) {
            return ParamValue.of(ParamValue.Kind.BOOLEAN, value.toString());
        }
        if (value instanceof Number) {
            return ParamValue.of(ParamValue.Kind.NUMBER, value.toString());
        }
        if (value instanceof String) {
            return ParamValue.string((String) value);
        }
        if (value instanceof List) {
            List<ParamValue> items = new ArrayList<>();
            for (Object item : (List<?>) value) {
                items.add(toParamValue(item));
            }
            return ParamValue.list(items);
        }
        return ParamValue.string(String.valueOf(value));
    }

    /** 解析 MyBatis 日志里的 "123(Long)" / "张三(String)" / "[1, 2](ArrayList)"。 */
    private static ParamValue valueFromText(String raw, String forcedType) {
        String value = raw.trim();
        String typeName = forcedType;

        if (typeName == null) {
            int suffix = findTypeSuffix(value);
            if (suffix > 0) {
                typeName = value.substring(suffix + 1, value.length() - 1).trim();
                value = value.substring(0, suffix).trim();
            }
        }

        if (value.equalsIgnoreCase("null")) {
            return ParamValue.nullValue();
        }
        if (isQuoted(value)) {
            return ParamValue.string(stripQuotes(value));
        }
        if (isNumber(value)) {
            return ParamValue.of(ParamValue.Kind.NUMBER, value);
        }
        if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false")) {
            return ParamValue.of(ParamValue.Kind.BOOLEAN, value.toLowerCase(Locale.ROOT));
        }
        if (value.startsWith("[") && value.endsWith("]")) {
            return ParamValue.list(parseList(value.substring(1, value.length() - 1)));
        }

        if (typeName != null) {
            String t = typeName.toLowerCase(Locale.ROOT);
            if (t.contains("bool")) {
                return ParamValue.of(ParamValue.Kind.BOOLEAN, value);
            }
            if (t.contains("int") || t.contains("long") || t.contains("short") || t.contains("byte")
                    || t.contains("float") || t.contains("double") || t.contains("decimal")
                    || t.contains("number") || t.contains("big")) {
                return ParamValue.of(ParamValue.Kind.NUMBER, value, typeName);
            }
            if (t.contains("list") || t.contains("array") || t.contains("collection") || t.contains("set")) {
                return ParamValue.list(parseList(value));
            }
        }
        return ParamValue.of(ParamValue.Kind.STRING, value, typeName);
    }

    private static List<ParamValue> parseList(String inner) {
        List<ParamValue> items = new ArrayList<>();
        for (String part : splitTopLevel(inner, ',')) {
            if (!part.trim().isEmpty()) {
                items.add(valueFromText(part, null));
            }
        }
        return items;
    }

    private static int findTypeSuffix(String value) {
        if (!value.endsWith(")")) {
            return -1;
        }
        int depth = 0;
        for (int i = value.length() - 1; i >= 0; i--) {
            char c = value.charAt(i);
            if (c == ')') {
                depth++;
            } else if (c == '(') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static boolean isQuoted(String value) {
        return value.length() >= 2
                && ((value.startsWith("'") && value.endsWith("'"))
                || (value.startsWith("\"") && value.endsWith("\"")));
    }

    private static String stripQuotes(String value) {
        String inner = value.substring(1, value.length() - 1);
        return inner.replace("''", "'").replace("\\'", "'");
    }

    private static boolean isNumber(String value) {
        if (value.isEmpty()) {
            return false;
        }
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** 按分隔符切分，忽略括号/数组/字符串内部的分隔符。 */
    public static List<String> splitTopLevel(String text, char delimiter) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        char quote = 0;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\' && i + 1 < text.length()) {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
                continue;
            }
            if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}') {
                depth--;
            } else if (c == delimiter && depth == 0) {
                parts.add(text.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(text.substring(start));
        return parts;
    }

    /** 极简 JSON 解析器，够用即可，避免引入依赖。 */
    private static final class JsonParser {
        private final String text;
        private int pos;

        private JsonParser(String text) {
            this.text = text;
        }

        private Object parseValue() {
            skipWhitespace();
            if (pos >= text.length()) {
                return null;
            }
            char c = text.charAt(pos);
            if (c == '{') {
                return parseObject();
            }
            if (c == '[') {
                return parseArray();
            }
            if (c == '"') {
                return parseString();
            }
            if (c == 't' || c == 'f' || c == 'n') {
                return parseLiteral();
            }
            return parseNumber();
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++; // {
            skipWhitespace();
            if (pos < text.length() && text.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (pos < text.length()) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                if (pos < text.length() && text.charAt(pos) == ':') {
                    pos++;
                }
                map.put(key, parseValue());
                skipWhitespace();
                if (pos < text.length() && text.charAt(pos) == ',') {
                    pos++;
                    continue;
                }
                if (pos < text.length() && text.charAt(pos) == '}') {
                    pos++;
                }
                break;
            }
            return map;
        }

        private List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            pos++; // [
            skipWhitespace();
            if (pos < text.length() && text.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (pos < text.length()) {
                list.add(parseValue());
                skipWhitespace();
                if (pos < text.length() && text.charAt(pos) == ',') {
                    pos++;
                    continue;
                }
                if (pos < text.length() && text.charAt(pos) == ']') {
                    pos++;
                }
                break;
            }
            return list;
        }

        private String parseString() {
            skipWhitespace();
            StringBuilder sb = new StringBuilder();
            if (pos < text.length() && text.charAt(pos) == '"') {
                pos++;
            }
            while (pos < text.length()) {
                char c = text.charAt(pos++);
                if (c == '"') {
                    break;
                }
                if (c == '\\' && pos < text.length()) {
                    char escaped = text.charAt(pos++);
                    switch (escaped) {
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 <= text.length()) {
                                sb.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                                pos += 4;
                            }
                            break;
                        default: sb.append(escaped);
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        private Object parseLiteral() {
            int start = pos;
            while (pos < text.length() && Character.isLetter(text.charAt(pos))) {
                pos++;
            }
            String literal = text.substring(start, pos);
            if ("true".equals(literal)) {
                return Boolean.TRUE;
            }
            if ("false".equals(literal)) {
                return Boolean.FALSE;
            }
            return null;
        }

        private Object parseNumber() {
            int start = pos;
            while (pos < text.length() && (Character.isDigit(text.charAt(pos))
                    || text.charAt(pos) == '-' || text.charAt(pos) == '+'
                    || text.charAt(pos) == '.' || text.charAt(pos) == 'e' || text.charAt(pos) == 'E')) {
                pos++;
            }
            String number = text.substring(start, pos);
            if (number.contains(".") || number.contains("e") || number.contains("E")) {
                return Double.parseDouble(number);
            }
            try {
                return Long.parseLong(number);
            } catch (NumberFormatException e) {
                return number;
            }
        }

        private void skipWhitespace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }
    }
}
