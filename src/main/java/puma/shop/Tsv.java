package puma.shop;

/** Escaping for the tab-separated state file: tabs, newlines and backslashes inside values are written as \t, \n, \\. */
final class Tsv {
    private Tsv() {}

    static String esc(String s) { return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r"); }

    static String unesc(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) { char n = s.charAt(++i); b.append(n == 't' ? '\t' : n == 'n' ? '\n' : n == 'r' ? '\r' : n); }
            else b.append(c);
        }
        return b.toString();
    }
}
