package com.codencode.myfi.core.format;

import java.util.HashMap;
import java.util.Map;

/**
 * Minimal pure-Java parser for flat JSON objects containing string, number, boolean, or null values.
 */
public final class JsonObjectParser {

    private final String input;
    private int index;

    private JsonObjectParser(String input) {
        this.input = input;
    }

    public static Map<String, String> parseFlatObject(String json) {
        if (json == null) {
            throw new IllegalArgumentException("JSON body cannot be null");
        }
        return new JsonObjectParser(json).parseObject();
    }

    private Map<String, String> parseObject() {
        Map<String, String> values = new HashMap<>();
        skipWhitespace();
        expect('{');
        skipWhitespace();
        if (peek() == '}') {
            index++;
            skipWhitespace();
            ensureEnd();
            return values;
        }

        while (true) {
            skipWhitespace();
            String key = readString();
            skipWhitespace();
            expect(':');
            skipWhitespace();
            String value = readScalarValue();
            values.put(key, value);
            skipWhitespace();
            char ch = nextChar();
            if (ch == '}') {
                break;
            }
            if (ch != ',') {
                throw new IllegalArgumentException("Expected ',' or '}' at position " + (index - 1));
            }
        }
        skipWhitespace();
        ensureEnd();
        return values;
    }

    private String readScalarValue() {
        char ch = peek();
        if (ch == '"') {
            return readString();
        }
        if (ch == '{' || ch == '[') {
            throw new IllegalArgumentException("Nested objects or arrays are not supported");
        }

        int start = index;
        while (index < input.length()) {
            char current = input.charAt(index);
            if (current == ',' || current == '}' || Character.isWhitespace(current)) {
                break;
            }
            index++;
        }
        String token = input.substring(start, index);
        if (token.isEmpty()) {
            throw new IllegalArgumentException("Empty value at position " + start);
        }
        if ("null".equals(token)) {
            return null;
        }
        return token;
    }

    private String readString() {
        expect('"');
        StringBuilder out = new StringBuilder();
        while (index < input.length()) {
            char ch = input.charAt(index++);
            if (ch == '"') {
                return out.toString();
            }
            if (ch != '\\') {
                out.append(ch);
                continue;
            }
            if (index >= input.length()) {
                throw new IllegalArgumentException("Unterminated escape sequence");
            }
            char escaped = input.charAt(index++);
            switch (escaped) {
                case '"':
                case '\\':
                case '/':
                    out.append(escaped);
                    break;
                case 'b':
                    out.append('\b');
                    break;
                case 'f':
                    out.append('\f');
                    break;
                case 'n':
                    out.append('\n');
                    break;
                case 'r':
                    out.append('\r');
                    break;
                case 't':
                    out.append('\t');
                    break;
                case 'u':
                    if (index + 4 > input.length()) {
                        throw new IllegalArgumentException("Invalid unicode escape");
                    }
                    String hex = input.substring(index, index + 4);
                    out.append((char) Integer.parseInt(hex, 16));
                    index += 4;
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported escape \\" + escaped);
            }
        }
        throw new IllegalArgumentException("Unterminated string literal");
    }

    private void skipWhitespace() {
        while (index < input.length() && Character.isWhitespace(input.charAt(index))) {
            index++;
        }
    }

    private void expect(char expected) {
        char actual = nextChar();
        if (actual != expected) {
            throw new IllegalArgumentException("Expected '" + expected + "' at position " + (index - 1));
        }
    }

    private char peek() {
        if (index >= input.length()) {
            throw new IllegalArgumentException("Unexpected end of JSON");
        }
        return input.charAt(index);
    }

    private char nextChar() {
        if (index >= input.length()) {
            throw new IllegalArgumentException("Unexpected end of JSON");
        }
        return input.charAt(index++);
    }

    private void ensureEnd() {
        if (index < input.length()) {
            throw new IllegalArgumentException("Unexpected trailing JSON content at position " + index);
        }
    }
}
