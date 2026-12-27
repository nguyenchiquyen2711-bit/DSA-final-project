package puma.ds;

import java.util.Comparator;

/** Stable top-down merge sort, O(n log n). Stability keeps equal keys in their original (e.g. relevance) order. */
public final class Sort {
    private Sort() {}

    public static <T> void merge(T[] a, Comparator<? super T> c) {
        if (a.length < 2) return;
        @SuppressWarnings("unchecked") T[] tmp = (T[]) new Object[a.length];
        sort(a, tmp, 0, a.length, c);
    }

    private static <T> void sort(T[] a, T[] t, int lo, int hi, Comparator<? super T> c) {
        if (hi - lo < 2) return;
        int mid = (lo + hi) >>> 1;
        sort(a, t, lo, mid, c); sort(a, t, mid, hi, c);
        int i = lo, j = mid, k = lo;
        while (i < mid && j < hi) t[k++] = c.compare(a[j], a[i]) < 0 ? a[j++] : a[i++];
        while (i < mid) t[k++] = a[i++];
        while (j < hi) t[k++] = a[j++];
        System.arraycopy(t, lo, a, lo, hi - lo);
    }
}
