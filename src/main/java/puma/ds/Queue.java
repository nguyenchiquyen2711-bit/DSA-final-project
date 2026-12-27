package puma.ds;

/** FIFO queue on a circular array (used for the order-processing queue). O(1) enqueue/dequeue. */
public final class Queue<T> {
    private Object[] a = new Object[16];
    private int head, n;

    public void enqueue(T x) {
        if (n == a.length) {
            Object[] b = new Object[n * 2];
            for (int i = 0; i < n; i++) b[i] = a[(head + i) % a.length];
            a = b; head = 0;
        }
        a[(head + n++) % a.length] = x;
    }

    @SuppressWarnings("unchecked")
    public T dequeue() {
        if (n == 0) return null;
        T x = (T) a[head]; a[head] = null; head = (head + 1) % a.length; n--;
        return x;
    }

    @SuppressWarnings("unchecked")
    public T peek() { return n == 0 ? null : (T) a[head]; }
    public int size() { return n; }
}
