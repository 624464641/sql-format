package com.xh.sqlformat.core;

/** SQL 词法单元。 */
public final class SqlToken {

    public enum Type {
        WHITESPACE, KEYWORD, IDENTIFIER, STRING, NUMBER,
        COMMENT, OPERATOR, PUNCTUATION, PLACEHOLDER
    }

    private final Type type;
    private final String text;
    private final int start;
    private final int end;

    public SqlToken(Type type, String text, int start, int end) {
        this.type = type;
        this.text = text;
        this.start = start;
        this.end = end;
    }

    public Type getType() {
        return type;
    }

    public String getText() {
        return text;
    }

    public int getStart() {
        return start;
    }

    public int getEnd() {
        return end;
    }

    @Override
    public String toString() {
        return type + "(" + text + ")";
    }
}
