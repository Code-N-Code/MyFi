package com.codencode.myfi.core.format;

public final class JsonWriter {
    private final StringBuilder builder = new StringBuilder();
    private boolean needsComma;

    public JsonWriter beginArray() {
        appendCommaIfNeeded();
        builder.append('[');
        needsComma = false;
        return this;
    }

    public JsonWriter endArray() {
        builder.append(']');
        needsComma = true;
        return this;
    }

    public JsonWriter beginObject() {
        appendCommaIfNeeded();
        builder.append('{');
        needsComma = false;
        return this;
    }

    public JsonWriter endObject() {
        builder.append('}');
        needsComma = true;
        return this;
    }

    public JsonWriter field(String key, String value) {
        appendKey(key);
        appendEscapedString(value != null ? value : "");
        needsComma = true;
        return this;
    }

    public JsonWriter field(String key, long value) {
        appendKey(key);
        builder.append(value);
        needsComma = true;
        return this;
    }

    public JsonWriter field(String key, boolean value) {
        appendKey(key);
        builder.append(value);
        needsComma = true;
        return this;
    }

    @Override
    public String toString() {
        return builder.toString();
    }

    private void appendKey(String key) {
        appendCommaIfNeeded();
        appendEscapedString(key);
        builder.append(':');
    }

    private void appendCommaIfNeeded() {
        if (needsComma) {
            builder.append(',');
        }
    }

    private void appendEscapedString(String value) {
        builder.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"':
                    builder.append("\\\"");
                    break;
                case '\\':
                    builder.append("\\\\");
                    break;
                case '\b':
                    builder.append("\\b");
                    break;
                case '\f':
                    builder.append("\\f");
                    break;
                case '\n':
                    builder.append("\\n");
                    break;
                case '\r':
                    builder.append("\\r");
                    break;
                case '\t':
                    builder.append("\\t");
                    break;
                default:
                    if (ch < 0x20) {
                        builder.append(String.format("\\u%04x", (int) ch));
                    } else {
                        builder.append(ch);
                    }
                    break;
            }
        }
        builder.append('"');
    }
}
