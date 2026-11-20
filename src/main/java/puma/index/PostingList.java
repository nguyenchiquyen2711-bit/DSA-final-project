package puma.index;

/**
 * Posting list of one term: document ids in strictly increasing order with packed per-field tf.
 * Bulk load appends in O(1); random insert/delete use binary search + array shift (O(n) worst case).
 */
public final class PostingList {
    private int[] ids = new int[4];
    private int[] tfs = new int[4];
    private int n;

    public int size() { return n; }
    public int id(int i) { return ids[i]; }
    public int tf(int i) { return tfs[i]; }
    public int capacity() { return ids.length; }

    /** @return position of doc or -1. */
    public int find(int doc) {
        int lo = 0, hi = n - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (ids[mid] < doc) lo = mid + 1; else if (ids[mid] > doc) hi = mid - 1; else return mid;
        }
        return -1;
    }

    private int lowerBound(int doc) {
        int lo = 0, hi = n;
        while (lo < hi) { int mid = (lo + hi) >>> 1; if (ids[mid] < doc) lo = mid + 1; else hi = mid; }
        return lo;
    }

    public void put(int doc, int packedTf) {
        if (n == 0 || ids[n - 1] < doc) { ensure(); ids[n] = doc; tfs[n++] = packedTf; return; }
        int p = lowerBound(doc);
        if (p < n && ids[p] == doc) { tfs[p] = packedTf; return; }
        ensure();
        System.arraycopy(ids, p, ids, p + 1, n - p);
        System.arraycopy(tfs, p, tfs, p + 1, n - p);
        ids[p] = doc; tfs[p] = packedTf; n++;
    }

    public boolean remove(int doc) {
        int p = find(doc);
        if (p < 0) return false;
        System.arraycopy(ids, p + 1, ids, p, n - p - 1);
        System.arraycopy(tfs, p + 1, tfs, p, n - p - 1);
        n--;
        return true;
    }

    private void ensure() {
        if (n == ids.length) {
            int[] a = new int[n * 2], b = new int[n * 2];
            System.arraycopy(ids, 0, a, 0, n);
            System.arraycopy(tfs, 0, b, 0, n);
            ids = a; tfs = b;
        }
    }
}
