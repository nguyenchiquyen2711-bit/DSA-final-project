package puma.search;

import puma.ds.IntList;
import puma.ds.TopK;
import puma.index.*;
import puma.model.Document;
import puma.model.Fields;

/**
 * search(query,k):
 *   1. parse -> completed words (AND) + optional prefix word
 *   2. prefix word: trie expansion, its postings are merged into per-document arrays (stamp trick, no hashing)
 *   3. completed words: iterate the SHORTEST posting list, probe the others by binary search
 *   4. score = sum over query words, over fields, of FIELD_WEIGHT * tf  (title 5, description 3, body 1)
 *   5. keep the best k with a bounded heap; ties -> smaller external id first (deterministic)
 * Methods are synchronized: the scratch arrays are shared, which keeps the per-query cost O(work), not O(N).
 */
public final class SearchEngine {
    private final DocStore store = new DocStore();
    private final InvertedIndex index = new InvertedIndex();
    private final TopK.Ranker ranker = (da, sa, db, sb) ->
            sa != sb ? sa > sb : store.get(da).id.compareTo(store.get(db).id) < 0;

    private int[] pScore = new int[1024], pStamp = new int[1024], pMask = new int[1024];
    private int curStamp;
    private final IntList touched = new IntList();
    private long visits;
    private int expanded;

    public DocStore store() { return store; }

    // ---------- updates (incremental) ----------
    public synchronized boolean add(Document d) {
        int s = store.add(d);
        if (s < 0) return false;
        index.index(s, d);
        return true;
    }

    public synchronized boolean update(Document d) {
        int s = store.lookup(d.id);
        if (s < 0) return false;
        index.unindex(s, store.get(s));
        store.replace(s, d);
        index.index(s, d);
        return true;
    }

    public synchronized boolean delete(String id) {
        int s = store.lookup(id);
        if (s < 0) return false;
        index.unindex(s, store.get(s));
        store.remove(s);
        return true;
    }

    public synchronized Document get(String id) {
        int s = store.lookup(id);
        return s < 0 ? null : store.get(s);
    }

    // ---------- query ----------
    public synchronized SearchResult search(String query, int k) {
        long t0 = System.nanoTime();
        SearchResult res = new SearchResult();
        visits = 0; expanded = 0;
        ParsedQuery q = QueryParser.parse(query);
        if (!q.isEmpty() && k > 0 && store.alive() > 0) run(q, k, res);
        res.postingVisits = visits;
        res.expandedTerms = expanded;
        res.nanos = System.nanoTime() - t0;
        return res;
    }

    private void run(ParsedQuery q, int k, SearchResult res) {
        int nc = q.completed.length;
        PostingList[] lists = new PostingList[nc];
        for (int i = 0; i < nc; i++) {
            Term t = index.trie.find(q.completed[i]);
            if (t == null || t.postings.size() == 0) return;
            lists[i] = t.postings;
        }
        for (int i = 1; i < nc; i++) {                       // insertion sort by size, shortest first
            PostingList x = lists[i];
            int j = i - 1;
            while (j >= 0 && lists[j].size() > x.size()) { lists[j + 1] = lists[j]; j--; }
            lists[j + 1] = x;
        }
        grow(store.slots());
        final int stamp = ++curStamp;
        touched.clear();
        boolean hasPrefix = q.prefix != null;

        if (hasPrefix) {
            index.trie.expand(q.prefix, t -> {
                expanded++;
                PostingList p = t.postings;
                for (int i = 0; i < p.size(); i++) {
                    int d = p.id(i), pk = p.tf(i);
                    if (pStamp[d] != stamp) {
                        pStamp[d] = stamp; pScore[d] = Fields.score(pk); pMask[d] = Fields.mask(pk);
                        touched.add(d);
                    } else { pScore[d] += Fields.score(pk); pMask[d] |= Fields.mask(pk); }
                }
                visits += p.size();
            });
            if (expanded == 0) return;
        }

        TopK top = new TopK(Math.max(1, Math.min(k, store.alive())), ranker);
        int matches = 0;
        if (nc > 0) {
            PostingList base = lists[0];
            for (int i = 0; i < base.size(); i++) {
                visits++;
                int d = base.id(i);
                if (hasPrefix && pStamp[d] != stamp) continue;
                int pk = base.tf(i), sc = Fields.score(pk), m = Fields.mask(pk);
                boolean ok = true;
                for (int j = 1; j < nc; j++) {
                    visits++;
                    int idx = lists[j].find(d);
                    if (idx < 0) { ok = false; break; }
                    int pj = lists[j].tf(idx);
                    sc += Fields.score(pj); m |= Fields.mask(pj);
                }
                if (!ok) continue;
                if (hasPrefix) { sc += pScore[d]; m |= pMask[d]; }
                matches++;
                top.offer(d, sc, m);
            }
        } else {
            for (int i = 0; i < touched.size(); i++) {
                int d = touched.get(i);
                matches++;
                top.offer(d, pScore[d], pMask[d]);
            }
        }

        int[][] best = top.drainBestFirst();
        res.totalMatches = matches;
        res.hits = new SearchResult.Hit[best[0].length];
        for (int i = 0; i < best[0].length; i++) res.hits[i] = hit(best[0][i], best[1][i], best[2][i], q);
    }

    private SearchResult.Hit hit(int slot, int score, int mask, ParsedQuery q) {
        Document d = store.get(slot);
        SearchResult.Hit h = new SearchResult.Hit();
        h.id = d.id; h.score = score; h.fieldMask = mask;
        h.titleHtml = Snippet.highlight(d.title, q);
        if ((mask & 4) != 0) { h.snippetField = 2; h.snippetHtml = Snippet.around(d.content, q, 160); }
        else if ((mask & 2) != 0) { h.snippetField = 1; h.snippetHtml = Snippet.around(d.description, q, 160); }
        else { h.snippetField = -1; h.snippetHtml = Snippet.plain(d.description, 160); }
        return h;
    }

    private void grow(int n) {
        if (pScore.length >= n) return;
        int m = Math.max(n, pScore.length * 2);
        pScore = new int[m]; pStamp = new int[m]; pMask = new int[m];
    }

    // ---------- statistics for the GUI ----------
    public synchronized long[] stats() {
        // docs, distinct terms, trie nodes, posting entries, index bytes (estimate), raw text chars
        return new long[]{store.alive(), index.trie.termCount(), index.trie.nodeCount(),
                index.trie.postingEntries(), index.trie.estimateBytes() + 12L * store.slots(), store.textBytes()};
    }
}
