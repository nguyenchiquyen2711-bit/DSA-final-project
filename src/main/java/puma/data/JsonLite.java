package puma.data;

import java.util.HashMap;
import java.util.Map;

/** Minimal parser for ONE flat JSON object (string/number/bool/null values). Returns null if malformed. */
public final class JsonLite {
    private final String s;
    private int p;

    private JsonLite(String s) { this.s = s; }

    public static Map<String, String> parseObject(String text) {
        try { return new JsonLite(text).object(); } catch (RuntimeException e) { return null; }
    }

    private void ws() { while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++; }
    private void expect(char c) { ws(); if (p >= s.length() || s.charAt(p) != c) throw new IllegalStateException(); p++; }

    private Map<String, String> object() {
        Map<String, String> m = new HashMap<>();
        expect('{');
        ws();
        if (s.charAt(p) == '}') return m;
        for (;;) {
            ws();
            String key = string();
            expect(':');
            ws();
            m.put(key, s.charAt(p) == '"' ? string() : raw());
            ws();
            if (s.charAt(p) == ',') { p++; continue; }
            expect('}');
            return m;
        }
    }

    private String raw() {
        int a = p;
        while (p < s.length() && ",}".indexOf(s.charAt(p)) < 0) p++;
        String v = s.substring(a, p).trim();
        return v.equals("null") ? "" : v;
    }

    private String string() {
        expect('"');
        StringBuilder b = new StringBuilder();
        for (;;) {
            char c = s.charAt(p++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            char e = s.charAt(p++);
            switch (e) {
                case 'n': b.append('\n'); break;
                case 't': b.append('\t'); break;
                case 'r': b.append('\r'); break;
                case 'b': b.append('\b'); break;
                case 'f': b.append('\f'); break;
                case 'u': b.append((char) Integer.parseInt(s.substring(p, p + 4), 16)); p += 4; break;
                default: b.append(e);       // \" \\ \/
            }
        }
    }
}
