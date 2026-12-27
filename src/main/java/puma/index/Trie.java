package puma.index;

/**
 * Character trie over index terms. Children are kept in a sorted char[] searched by binary search,
 * so prefix expansion visits terms in alphabetical (deterministic) order.
 */
public final class Trie {
    static final class Node {
        char[] keys = new char[0];
        Node[] kids = new Node[0];
        Term term;     // non-null when a word ends here
    }

    public interface TermVisitor { void visit(Term t); }

    private final Node root = new Node();
    private int nodeCount = 1, termCount;

    public int nodeCount() { return nodeCount; }
    public int termCount() { return termCount; }

    private static int indexOf(Node x, char c) {
        int lo = 0, hi = x.keys.length - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (x.keys[mid] < c) lo = mid + 1; else if (x.keys[mid] > c) hi = mid - 1; else return mid;
        }
        return -(lo + 1);
    }

    private Node child(Node x, char c, boolean create) {
        int i = indexOf(x, c);
        if (i >= 0) return x.kids[i];
        if (!create) return null;
        int p = -(i + 1), m = x.keys.length;
        char[] nk = new char[m + 1];
        Node[] nn = new Node[m + 1];
        System.arraycopy(x.keys, 0, nk, 0, p);
        System.arraycopy(x.kids, 0, nn, 0, p);
        nk[p] = c; nn[p] = new Node();
        System.arraycopy(x.keys, p, nk, p + 1, m - p);
        System.arraycopy(x.kids, p, nn, p + 1, m - p);
        x.keys = nk; x.kids = nn;
        nodeCount++;
        return nn[p];
    }

    public Term getOrCreate(String word) {
        Node x = root;
        for (int i = 0; i < word.length(); i++) x = child(x, word.charAt(i), true);
        if (x.term == null) { x.term = new Term(); x.term.word = word; termCount++; }
        return x.term;
    }

    public Term find(String word) {
        Node x = root;
        for (int i = 0; i < word.length() && x != null; i++) x = child(x, word.charAt(i), false);
        return x == null ? null : x.term;
    }

    /** Visits every term starting with prefix (including the prefix itself) that still has postings. */
    public void expand(String prefix, TermVisitor v) {
        Node x = root;
        for (int i = 0; i < prefix.length() && x != null; i++) x = child(x, prefix.charAt(i), false);
        if (x != null) dfs(x, v);
    }

    private void dfs(Node x, TermVisitor v) {
        if (x.term != null && x.term.postings.size() > 0) v.visit(x.term);
        for (Node k : x.kids) dfs(k, v);
    }

    public interface FuzzyVisitor { void visit(Term t, int distance); }

    /**
     * Visits every term (with postings) whose edit distance to `word` is <= maxDist (insert, delete, substitute,
     * swap of two neighbours). Walks the trie keeping one DP row per depth and abandons a branch as soon as
     * the whole row exceeds maxDist, so only a small part of the dictionary is touched.
     */
    public void fuzzy(String word, int maxDist, FuzzyVisitor v) {
        int[] row = new int[word.length() + 1];
        for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 0; i < root.kids.length; i++) fuzzyWalk(root.kids[i], root.keys[i], '\0', word, null, row, maxDist, v);
    }

    private void fuzzyWalk(Node x, char c, char pc, String word, int[] prev2, int[] prev, int maxDist, FuzzyVisitor v) {
        int m = word.length();
        int[] cur = new int[m + 1];
        cur[0] = prev[0] + 1;
        int min = cur[0];
        for (int j = 1; j <= m; j++) {
            int d = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (word.charAt(j - 1) == c ? 0 : 1));
            if (prev2 != null && j > 1 && c == word.charAt(j - 2) && pc == word.charAt(j - 1)) d = Math.min(d, prev2[j - 2] + 1);
            cur[j] = d;
            if (d < min) min = d;
        }
        if (x.term != null && x.term.postings.size() > 0 && cur[m] <= maxDist) v.visit(x.term, cur[m]);
        if (min > maxDist) return;
        for (int i = 0; i < x.kids.length; i++) fuzzyWalk(x.kids[i], x.keys[i], c, word, prev, cur, maxDist, v);
    }

    /** Rough heap estimate (bytes) of the trie and its posting lists. */
    public long estimateBytes() { return estimate(root); }

    private long estimate(Node x) {
        long b = 40 + (16 + 2L * x.keys.length) + (16 + 4L * x.kids.length);
        if (x.term != null) b += 48 + 2L * 16 + 8L * x.term.postings.capacity() + 16;
        for (Node k : x.kids) b += estimate(k);
        return b;
    }

    public long postingEntries() { return entries(root); }

    private long entries(Node x) {
        long c = x.term == null ? 0 : x.term.postings.size();
        for (Node k : x.kids) c += entries(k);
        return c;
    }
}
