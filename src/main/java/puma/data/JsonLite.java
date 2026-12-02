package puma.data;

import java.util.HashMap;
import java.util.Map;


public final class JsonLite {

    private final String s;
    private int p;

    private JsonLite(String s) {
        this.s = s;
    }

    public static Map<String, String> parseObject(String text) {
        if (text == null) {
            return null;
        }

        try {
            JsonLite parser = new JsonLite(text);
            Map<String, String> result = parser.object();

            parser.ws();

            // Reject unexpected trailing characters.
            if (parser.p != parser.s.length()) {
                return null;
            }

            return result;

        } catch (RuntimeException e) {
            return null;
        }
    }

    private void ws() {
        while (p < s.length() && Character.isWhitespace(s.charAt(p))) {
            p++;
        }
    }

    private void expect(char expected) {
        ws();

        if (p >= s.length() || s.charAt(p) != expected) {
            throw new IllegalStateException("Unexpected character");
        }

        p++;
    }

    private Map<String, String> object() {
        Map<String, String> map = new HashMap<>();

        expect('{');
        ws();

        if (p < s.length() && s.charAt(p) == '}') {
            p++;
            return map;
        }

        while (true) {
            ws();

            String key = string();

            expect(':');
            ws();

            String value;

            if (p >= s.length()) {
                throw new IllegalStateException("Missing value");
            }

            if (s.charAt(p) == '"') {
                value = string();
            } else {
                value = raw();
            }

            map.put(key, value);

            ws();

            if (p >= s.length()) {
                throw new IllegalStateException("Unclosed object");
            }

            if (s.charAt(p) == ',') {
                p++;
                continue;
            }

            expect('}');
            return map;
        }
    }

    private String raw() {
        int start = p;

        while (p < s.length() && s.charAt(p) != ',' && s.charAt(p) != '}') {
            p++;
        }

        String value = s.substring(start, p).trim();

        if (value.equals("null")) {
            return "";
        }

        if (value.equals("true") || value.equals("false")) {
            return value;
        }

        // Validate JSON number syntax.
        if (!value.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) {
            throw new IllegalStateException("Invalid JSON value");
        }

        return value;
    }

    private String string() {
        expect('"');

        StringBuilder result = new StringBuilder();

        while (p < s.length()) {
            char c = s.charAt(p++);

            if (c == '"') {
                return result.toString();
            }

            if (c < 0x20) {
                throw new IllegalStateException("Invalid control character");
            }

            if (c != '\\') {
                result.append(c);
                continue;
            }

            if (p >= s.length()) {
                throw new IllegalStateException("Incomplete escape");
            }

            char escaped = s.charAt(p++);

            switch (escaped) {
                case '"':
                    result.append('"');
                    break;
                case '\\':
                    result.append('\\');
                    break;
                case '/':
                    result.append('/');
                    break;
                case 'b':
                    result.append('\b');
                    break;
                case 'f':
                    result.append('\f');
                    break;
                case 'n':
                    result.append('\n');
                    break;
                case 'r':
                    result.append('\r');
                    break;
                case 't':
                    result.append('\t');
                    break;
                case 'u':
                    if (p + 4 > s.length()) {
                        throw new IllegalStateException("Incomplete Unicode escape");
                    }

                    String hex = s.substring(p, p + 4);

                    if (!hex.matches("[0-9a-fA-F]{4}")) {
                        throw new IllegalStateException("Invalid Unicode escape");
                    }

                    result.append((char) Integer.parseInt(hex, 16));
                    p += 4;
                    break;
                default:
                    throw new IllegalStateException("Invalid escape");
            }
        }

        throw new IllegalStateException("Unclosed string");
    }
}
