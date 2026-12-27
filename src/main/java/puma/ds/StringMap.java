package puma.ds;

/** Generic hash map String -> V, separate chaining (linked list per bucket). */
public final class StringMap<V> {
    private static final class Node<V> {
        final String key; V value; Node<V> next;
        Node(String k, V v, Node<V> n) { key = k; value = v; next = n; }
    }

    @SuppressWarnings("unchecked")
    private Node<V>[] b = (Node<V>[]) new Node[256];
    private int size;

    private static int hash(String k) { int h = k.hashCode(); return h ^ (h >>> 16); }
    public int size() { return size; }

    public V get(String key) {
        for (Node<V> x = b[hash(key) & (b.length - 1)]; x != null; x = x.next) if (x.key.equals(key)) return x.value;
        return null;
    }

    public void put(String key, V v) {
        int i = hash(key) & (b.length - 1);
        for (Node<V> x = b[i]; x != null; x = x.next) if (x.key.equals(key)) { x.value = v; return; }
        b[i] = new Node<>(key, v, b[i]);
        if (++size > b.length * 3 / 4) grow();
    }

    public V remove(String key) {
        int i = hash(key) & (b.length - 1);
        Node<V> prev = null;
        for (Node<V> x = b[i]; x != null; prev = x, x = x.next)
            if (x.key.equals(key)) { if (prev == null) b[i] = x.next; else prev.next = x.next; size--; return x.value; }
        return null;
    }

    /** Values in unspecified order (copy into a plain array). */
    @SuppressWarnings("unchecked")
    public V[] values(V[] into) {
        java.util.ArrayList<V> l = new java.util.ArrayList<>();
        for (Node<V> h : b) for (Node<V> x = h; x != null; x = x.next) l.add(x.value);
        return l.toArray(into);
    }

    @SuppressWarnings("unchecked")
    private void grow() {
        Node<V>[] old = b;
        b = (Node<V>[]) new Node[old.length * 2];
        for (Node<V> h : old) for (Node<V> x = h; x != null; ) {
            Node<V> nx = x.next; int i = hash(x.key) & (b.length - 1);
            x.next = b[i]; b[i] = x; x = nx;
        }
    }
}
