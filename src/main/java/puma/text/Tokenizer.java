package puma.text;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Tokenisation rule (documented in README): a token is a maximal run of Unicode letters/digits (combining
 * accent marks stay inside the token), lower-cased and diacritic-folded: "Giày" and "giay" both give "giay",
 * "đen" gives "den". Every other character is a separator. Token offsets always refer to the ORIGINAL text,
 * so highlighting is unaffected by folding.
 */
public final class Tokenizer {
    public interface Sink { void token(String token, int start, int end); }

    private static final char[] FOLD = new char[0x1F00];
    static {
        for (int c = 0; c < FOLD.length; c++) {
            FOLD[c] = (char) c;
            String d = Normalizer.normalize(String.valueOf((char) c), Normalizer.Form.NFD);
            if (d.length() > 1 && d.charAt(0) < 128) FOLD[c] = d.charAt(0);   // precomposed accented letter -> base letter
        }
        FOLD['\u0111'] = 'd';   // đ has no decomposition
    }

    private Tokenizer() {}

    /** True for characters that belong inside a token: letters, digits and combining accent marks. */
    public static boolean isTokenChar(char c) {
        return Character.isLetterOrDigit(c) || Character.getType(c) == Character.NON_SPACING_MARK;
    }

    /** Lower-cases and strips diacritics (the same rule the index uses). */
    public static String normalize(String s) {
        String low = s.toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(low.length());
        for (int i = 0; i < low.length(); i++) {
            char c = low.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) continue;
            b.append(c < FOLD.length ? FOLD[c] : c);
        }
        return b.toString();
    }

    public static void scan(String text, Sink sink) {
        int n = text.length(), i = 0;
        while (i < n) {
            while (i < n && !Character.isLetterOrDigit(text.charAt(i))) i++;
            int s = i;
            while (i < n && isTokenChar(text.charAt(i))) i++;
            if (i > s) sink.token(normalize(text.substring(s, i)), s, i);
        }
    }
}
