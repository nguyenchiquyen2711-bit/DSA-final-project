package puma.search;

public final class SearchResult {
    public static final class Hit {
        public String id;
        public int score;
        public int fieldMask;       // bit0 title, bit1 description, bit2 body
        public String titleHtml;    // escaped + <mark>
        public int snippetField;    // 1 = description, 2 = body, -1 = description start (title-only match)
        public String snippetHtml;
    }

    public Hit[] hits = new Hit[0];
    public int totalMatches;        // all matching documents, not only the top-k
    public long nanos;              // end-to-end search time inside the engine
    public long postingVisits;      // posting entries read/probed
    public int expandedTerms;       // dictionary terms produced by the prefix expansion
}
