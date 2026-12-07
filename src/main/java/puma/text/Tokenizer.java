package puma.text;

import java.util.Locale;

public final class Tokenizer {
    public interface Sink { void token(String token, int start, int end); }

    private Tokenizer() {}

    public static void scan(String text, Sink sink) {
        int n = text.length(), i = 0;
        while (i < n) {
            while (i < n && !Character.isLetterOrDigit(text.charAt(i))) i++;
            int s = i;
            while (i < n && Character.isLetterOrDigit(text.charAt(i))) i++;
            if (i > s) sink.token(text.substring(s, i).toLowerCase(Locale.ROOT), s, i);
        }
    }
}
