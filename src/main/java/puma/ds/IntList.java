package puma.ds;

/** Growable int array (dynamic array). Amortised O(1) add. */
public final class IntList {
    private int[] a = new int[16];
    private int n;

    public void add(int v) {
        if (n == a.length) {
            int[] b = new int[n * 2];
            System.arraycopy(a, 0, b, 0, n);
            a = b;
        }
        a[n++] = v;
    }
    public int get(int i) { return a[i]; }
    public int size() { return n; }
    public void clear() { n = 0; }
}
