package puma.search;

import puma.text.Tokenizer;

/** Builds HTML-safe highlighted text (<mark>) and context snippets. */
public final class Snippet {
    private Snippet() {}

    public static String escape(String s) {
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    /** Whole text, escaped, with every matching token wrapped in <mark>. */
    public static String highlight(String text, ParsedQuery q) { return mark(text, 0, text.length(), q); }

    /** ~maxLen characters of context around the first matching token. */
    public static String around(String text, ParsedQuery q, int maxLen) {
        final int[] first = {-1};
        Tokenizer.scan(text, (t, s, e) -> { if (first[0] < 0 && q.matches(t)) first[0] = s; });
        int fs = Math.max(first[0], 0);
        int start = Math.max(0, fs - maxLen / 3);
        while (start > 0 && start < fs && Character.isLetterOrDigit(text.charAt(start - 1))) start--;
        int end = Math.min(text.length(), start + maxLen);
        while (end < text.length() && Character.isLetterOrDigit(text.charAt(end))) end++;
        return (start > 0 ? "… " : "") + mark(text, start, end, q) + (end < text.length() ? " …" : "");
    }

    /** First maxLen characters, no highlighting (used when only the title matched). */
    public static String plain(String text, int maxLen) {
        int end = Math.min(text.length(), maxLen);
        return escape(text.substring(0, end)) + (end < text.length() ? " …" : "");
    }

    private static String mark(String text, int from, int to, ParsedQuery q) {
        final String sub = text.substring(from, to);
        final StringBuilder sb = new StringBuilder();
        final int[] last = {0};
        Tokenizer.scan(sub, (t, s, e) -> {
            if (q.matches(t)) {
                sb.append(escape(sub.substring(last[0], s))).append("<mark>")
                  .append(escape(sub.substring(s, e))).append("</mark>");
                last[0] = e;
            }
        });
        return sb.append(escape(sub.substring(last[0]))).toString();
    }
}
