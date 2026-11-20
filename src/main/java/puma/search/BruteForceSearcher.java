package puma.search;

import java.util.*;
import puma.index.DocStore;
import puma.model.Document;
import puma.model.Fields;
import puma.text.Tokenizer;

/**
 * Oracle: scans EVERY document with plain java.util collections and applies the same rules
 * (AND on completed words, prefix on last word, weights, tf cap, tie -> smaller id).
 * Deliberately shares no index code with SearchEngine, so equality of results is a real check.
 */
public final class BruteForceSearcher {
    private BruteForceSearcher() {}

    public static final class Match { public String id; public int score, mask; }

    public static List<Match> search(DocStore store, String query, int k) {
        List<Match> out = new ArrayList<>();
        ParsedQuery q = QueryParser.parse(query);
        if (q.isEmpty() || k <= 0) return out;
        for (int s = 0; s < store.slots(); s++) {
            Document d = store.get(s);
            if (d == null) continue;
            final Map<String, int[]> tf = new HashMap<>();
            for (int f = 0; f < 3; f++) {
                final int ff = f;
                Tokenizer.scan(d.field(f), (t, a, b) -> {
                    int[] x = tf.computeIfAbsent(t, key -> new int[3]);
                    if (x[ff] < Fields.TF_CAP) x[ff]++;
                });
            }
            int score = 0, mask = 0;
            boolean ok = true;
            for (String c : q.completed) {
                int[] x = tf.get(c);
                if (x == null) { ok = false; break; }
                for (int f = 0; f < 3; f++) if (x[f] > 0) { score += Fields.WEIGHT[f] * x[f]; mask |= 1 << f; }
            }
            if (ok && q.prefix != null) {
                boolean any = false;
                for (Map.Entry<String, int[]> e : tf.entrySet()) {
                    if (!e.getKey().startsWith(q.prefix)) continue;
                    any = true;
                    for (int f = 0; f < 3; f++)
                        if (e.getValue()[f] > 0) { score += Fields.WEIGHT[f] * e.getValue()[f]; mask |= 1 << f; }
                }
                ok = any;
            }
            if (ok) { Match m = new Match(); m.id = d.id; m.score = score; m.mask = mask; out.add(m); }
        }
        out.sort((a, b) -> a.score != b.score ? Integer.compare(b.score, a.score) : a.id.compareTo(b.id));
        return out.size() > k ? new ArrayList<>(out.subList(0, k)) : out;
    }

    /** @return null when identical (ids, scores, field masks, order), else a description of the difference. */
    public static String diff(SearchResult r, List<Match> o) {
        if (r.hits.length != o.size()) return "count " + r.hits.length + " vs oracle " + o.size();
        for (int i = 0; i < o.size(); i++) {
            SearchResult.Hit h = r.hits[i];
            Match m = o.get(i);
            if (!h.id.equals(m.id) || h.score != m.score || h.fieldMask != m.mask)
                return "rank " + i + ": " + h.id + "/" + h.score + "/" + h.fieldMask
                        + " vs oracle " + m.id + "/" + m.score + "/" + m.mask;
        }
        return null;
    }
}
