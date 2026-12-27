package puma.ds;

/** LIFO stack on a growable array (used for cart Undo). Bounded: oldest entries are dropped past `cap`. */
public final class Stack<T> {
    private Object[] a = new Object[16];
    private int n;
    private final int cap;

    public Stack(int cap) { this.cap = cap; }

    public void push(T x) {
        if (n == cap) { System.arraycopy(a, 1, a, 0, n - 1); n--; }
        if (n == a.length) a = java.util.Arrays.copyOf(a, n * 2);
        a[n++] = x;
    }

    @SuppressWarnings("unchecked")
    public T pop() { if (n == 0) return null; T x = (T) a[--n]; a[n] = null; return x; }
    public int size() { return n; }
}
