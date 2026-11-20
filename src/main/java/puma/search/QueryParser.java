package puma.search;

import java.util.ArrayList;
import puma.text.Tokenizer;

/**
 * Rules: same tokenizer as the index (case-insensitive). If the query text ENDS with a letter/digit the
 * last token is a prefix (user is still typing); otherwise every token is complete. Repeated completed
 * tokens are collapsed. Empty / punctuation-only queries return no results.
 */
public final class QueryParser {
    private QueryParser() {}

    public static ParsedQuery parse(String query) {
        ArrayList<String> toks = new ArrayList<>();
        Tokenizer.scan(query == null ? "" : query, (t, s, e) -> toks.add(t));
        if (toks.isEmpty()) return new ParsedQuery(new String[0], null);
        boolean typing = Character.isLetterOrDigit(query.charAt(query.length() - 1));
        int end = typing ? toks.size() - 1 : toks.size();
        ArrayList<String> done = new ArrayList<>();
        for (int i = 0; i < end; i++) if (!done.contains(toks.get(i))) done.add(toks.get(i));
        return new ParsedQuery(done.toArray(new String[0]), typing ? toks.get(toks.size() - 1) : null);
    }
}
