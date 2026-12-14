package ai.autotouch.sdk;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal, zero-dependency RFC 8259 JSON serializer and parser for SDK payloads.
 */
final class JsonCodec {
    private static final int MAX_DEPTH = 128;

    private JsonCodec() {
    }

    static String toJson(Object value) {
        StringBuilder sb = new StringBuilder();
        writeValue(sb, value, 0);
        return sb.toString();
    }

    static Object parse(String json) {
        if (json == null) {
            throw new IllegalArgumentException("JSON input must not be null");
        }
        Parser parser = new Parser(json);
        Object value = parser.parseValue(0);
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw new IllegalArgumentException("Unexpected trailing character at index " + parser.pos);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> parseObject(String json) {
        Object parsed = parse(json);
        if (!(parsed instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Expected JSON object");
        }
        return (Map<String, Object>) parsed;
    }

    private static void writeValue(StringBuilder sb, Object value, int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException("JSON nesting exceeds maximum depth of " + MAX_DEPTH);
        }
        if (value == null) {
            sb.append("null");
        } else if (value instanceof Boolean) {
            sb.append(((Boolean) value) ? "true" : "false");
        } else if (value instanceof CharSequence) {
            writeString(sb, value.toString());
        } else if (value instanceof Character) {
            writeString(sb, String.valueOf(value));
        } else if (value instanceof Number) {
            writeNumber(sb, (Number) value);
        } else if (value instanceof Map<?, ?>) {
            writeObject(sb, (Map<?, ?>) value, depth + 1);
        } else if (value instanceof Iterable<?>) {
            writeIterable(sb, (Iterable<?>) value, depth + 1);
        } else if (value.getClass().isArray()) {
            writeArray(sb, value, depth + 1);
        } else {
            throw new IllegalArgumentException(
                    "Unsupported JSON value type: " + value.getClass().getName());
        }
    }

    private static void writeNumber(StringBuilder sb, Number number) {
        if (number instanceof Double) {
            double d = (Double) number;
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException("Non-finite double cannot be serialized to JSON: " + d);
            }
            sb.append(d);
        } else if (number instanceof Float) {
            float f = (Float) number;
            if (!Float.isFinite(f)) {
                throw new IllegalArgumentException("Non-finite float cannot be serialized to JSON: " + f);
            }
            sb.append(f);
        } else if (number instanceof BigDecimal) {
            sb.append(((BigDecimal) number).toPlainString());
        } else if (number instanceof BigInteger
                || number instanceof Long
                || number instanceof Integer
                || number instanceof Short
                || number instanceof Byte) {
            sb.append(number.toString());
        } else {
            double d = number.doubleValue();
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException("Non-finite number cannot be serialized to JSON: " + number);
            }
            sb.append(number.toString());
        }
    }

    private static void writeObject(StringBuilder sb, Map<?, ?> map, int depth) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                throw new IllegalArgumentException("JSON object keys must not be null");
            }
            if (!first) {
                sb.append(',');
            }
            first = false;
            writeString(sb, String.valueOf(entry.getKey()));
            sb.append(':');
            writeValue(sb, entry.getValue(), depth);
        }
        sb.append('}');
    }

    private static void writeIterable(StringBuilder sb, Iterable<?> iterable, int depth) {
        sb.append('[');
        boolean first = true;
        for (Object item : iterable) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            writeValue(sb, item, depth);
        }
        sb.append(']');
    }

    private static void writeArray(StringBuilder sb, Object array, int depth) {
        sb.append('[');
        int length = Array.getLength(array);
        for (int i = 0; i < length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            writeValue(sb, Array.get(array, i), depth);
        }
        sb.append(']');
    }

    private static void writeString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
    }

    private static final class Parser {
        private final String input;
        private final int length;
        private int pos;

        Parser(String input) {
            this.input = input;
            this.length = input.length();
            this.pos = 0;
        }

        boolean isAtEnd() {
            return pos >= length;
        }

        void skipWhitespace() {
            while (pos < length) {
                char c = input.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        Object parseValue(int depth) {
            if (depth > MAX_DEPTH) {
                throw new IllegalArgumentException("JSON nesting exceeds maximum depth of " + MAX_DEPTH);
            }
            skipWhitespace();
            if (isAtEnd()) {
                throw new IllegalArgumentException("Unexpected end of JSON input");
            }
            char c = input.charAt(pos);
            switch (c) {
                case '{':
                    return parseObject(depth + 1);
                case '[':
                    return parseArray(depth + 1);
                case '"':
                    return parseString();
                case 't':
                    expectLiteral("true");
                    return Boolean.TRUE;
                case 'f':
                    expectLiteral("false");
                    return Boolean.FALSE;
                case 'n':
                    expectLiteral("null");
                    return null;
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        return parseNumber();
                    }
                    throw new IllegalArgumentException("Unexpected character '" + c + "' at index " + pos);
            }
        }

        private Map<String, Object> parseObject(int depth) {
            pos++; // consume '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (!isAtEnd() && input.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (isAtEnd() || input.charAt(pos) != '"') {
                    throw new IllegalArgumentException("Expected object key string at index " + pos);
                }
                String key = parseString();
                skipWhitespace();
                if (isAtEnd() || input.charAt(pos) != ':') {
                    throw new IllegalArgumentException("Expected ':' after object key at index " + pos);
                }
                pos++;
                Object value = parseValue(depth);
                map.put(key, value);
                skipWhitespace();
                if (isAtEnd()) {
                    throw new IllegalArgumentException("Unterminated JSON object");
                }
                char next = input.charAt(pos);
                if (next == '}') {
                    pos++;
                    return map;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("Expected ',' or '}' in object at index " + pos);
                }
                pos++;
            }
        }

        private List<Object> parseArray(int depth) {
            pos++; // consume '['
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (!isAtEnd() && input.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                Object value = parseValue(depth);
                list.add(value);
                skipWhitespace();
                if (isAtEnd()) {
                    throw new IllegalArgumentException("Unterminated JSON array");
                }
                char next = input.charAt(pos);
                if (next == ']') {
                    pos++;
                    return list;
                }
                if (next != ',') {
                    throw new IllegalArgumentException("Expected ',' or ']' in array at index " + pos);
                }
                pos++;
            }
        }

        private String parseString() {
            pos++; // consume opening '"'
            StringBuilder sb = new StringBuilder();
            while (pos < length) {
                char c = input.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c < 0x20) {
                    throw new IllegalArgumentException("Unescaped control character in JSON string at index " + (pos - 1));
                }
                if (c == '\\') {
                    if (pos >= length) {
                        throw new IllegalArgumentException("Unterminated escape sequence in JSON string");
                    }
                    char esc = input.charAt(pos++);
                    switch (esc) {
                        case '"':
                            sb.append('"');
                            break;
                        case '\\':
                            sb.append('\\');
                            break;
                        case '/':
                            sb.append('/');
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'n':
                            sb.append('\n');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'u':
                            if (pos + 4 > length) {
                                throw new IllegalArgumentException("Incomplete unicode escape at index " + pos);
                            }
                            String hex = input.substring(pos, pos + 4);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException ex) {
                                throw new IllegalArgumentException("Invalid unicode escape \\u" + hex, ex);
                            }
                            pos += 4;
                            break;
                        default:
                            throw new IllegalArgumentException("Invalid escape character '\\" + esc + "' at index " + (pos - 1));
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Number parseNumber() {
            int start = pos;
            if (input.charAt(pos) == '-') {
                pos++;
                if (isAtEnd()) {
                    throw new IllegalArgumentException("Invalid number at index " + start);
                }
            }
            char firstDigit = input.charAt(pos);
            if (firstDigit == '0') {
                pos++;
                if (!isAtEnd() && isDigit(input.charAt(pos))) {
                    throw new IllegalArgumentException("Leading zeros are not permitted in JSON numbers at index " + start);
                }
            } else if (firstDigit >= '1' && firstDigit <= '9') {
                while (!isAtEnd() && isDigit(input.charAt(pos))) {
                    pos++;
                }
            } else {
                throw new IllegalArgumentException("Invalid number at index " + start);
            }

            boolean isFloating = false;
            if (!isAtEnd() && input.charAt(pos) == '.') {
                isFloating = true;
                pos++;
                if (isAtEnd() || !isDigit(input.charAt(pos))) {
                    throw new IllegalArgumentException("Expected digit after decimal point at index " + pos);
                }
                while (!isAtEnd() && isDigit(input.charAt(pos))) {
                    pos++;
                }
            }

            if (!isAtEnd() && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
                isFloating = true;
                pos++;
                if (!isAtEnd() && (input.charAt(pos) == '+' || input.charAt(pos) == '-')) {
                    pos++;
                }
                if (isAtEnd() || !isDigit(input.charAt(pos))) {
                    throw new IllegalArgumentException("Expected exponent digit at index " + pos);
                }
                while (!isAtEnd() && isDigit(input.charAt(pos))) {
                    pos++;
                }
            }

            String token = input.substring(start, pos);
            if (isFloating) {
                return Double.parseDouble(token);
            }
            try {
                return Long.parseLong(token);
            } catch (NumberFormatException ex) {
                return new BigInteger(token);
            }
        }

        private void expectLiteral(String literal) {
            if (!input.startsWith(literal, pos)) {
                throw new IllegalArgumentException("Expected '" + literal + "' at index " + pos);
            }
            pos += literal.length();
        }

        private static boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }
    }
}
