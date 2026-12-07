package puma.search;

import java.util.ArrayList;
import puma.text.Tokenizer;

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
