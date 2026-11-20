package puma.ds;

/**
 * Bounded binary min-heap that keeps the k best (docId, score, fieldMask) entries.
 * The root is the WORST kept entry, so each offer costs O(log k).
 */
public final class TopK {
    /** Total order on entries; must be deterministic (ties broken by document id). */
    public interface Ranker { boolean better(int docA, int scoreA, int docB, int scoreB); }

    private final int k;
    private final Ranker r;
    private final int[] doc, score, mask;
    private int n;

    public TopK(int k, Ranker r) {
        this.k = k; this.r = r;
        doc = new int[k]; score = new int[k]; mask = new int[k];
    }

    public void offer(int d, int s, int m) {
        if (n < k) {
            doc[n] = d; score[n] = s; mask[n] = m;
            siftUp(n++);
        } else if (r.better(d, s, doc[0], score[0])) {
            doc[0] = d; score[0] = s; mask[0] = m;
            siftDown(0);
        }
    }

    public int size() { return n; }

    /** Empties the heap; returns {doc[], score[], mask[]} ordered best-first. */
    public int[][] drainBestFirst() {
        int cnt = n;
        int[][] out = { new int[cnt], new int[cnt], new int[cnt] };
        for (int i = cnt - 1; i >= 0; i--) {   // pop worst first -> fill from the back
            out[0][i] = doc[0]; out[1][i] = score[0]; out[2][i] = mask[0];
            n--;
            if (n > 0) { move(n, 0); siftDown(0); }
        }
        return out;
    }

    // heap order: parent is WORSE than children
    private boolean worse(int i, int j) { return r.better(doc[j], score[j], doc[i], score[i]); }

    private void siftUp(int i) {
        while (i > 0) {
            int p = (i - 1) / 2;
            if (worse(i, p)) { swap(i, p); i = p; } else break;
        }
    }

    private void siftDown(int i) {
        for (;;) {
            int l = 2 * i + 1, rr = l + 1, w = i;
            if (l < n && worse(l, w)) w = l;
            if (rr < n && worse(rr, w)) w = rr;
            if (w == i) return;
            swap(i, w); i = w;
        }
    }

    private void move(int from, int to) { doc[to] = doc[from]; score[to] = score[from]; mask[to] = mask[from]; }
    private void swap(int i, int j) {
        int t = doc[i]; doc[i] = doc[j]; doc[j] = t;
        t = score[i]; score[i] = score[j]; score[j] = t;
        t = mask[i]; mask[i] = mask[j]; mask[j] = t;
    }
}
