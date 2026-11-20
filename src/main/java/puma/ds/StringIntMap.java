package puma.ds;

/** Hash map String -> int using separate chaining; each bucket is a singly linked list. */
public final class StringIntMap {
    private static final class Node {
        final String key; int value; Node next;
        Node(String k, int v, Node nx) { key = k; value = v; next = nx; }
    }

    private Node[] buckets = new Node[1024];
    private int size;

    private static int hash(String k) { int h = k.hashCode(); return h ^ (h >>> 16); }

    /** @return value or -1 if absent (values must be >= 0). */
    public int get(String key) {
        for (Node x = buckets[hash(key) & (buckets.length - 1)]; x != null; x = x.next)
            if (x.key.equals(key)) return x.value;
        return -1;
    }

    public void put(String key, int value) {
        int i = hash(key) & (buckets.length - 1);
        for (Node x = buckets[i]; x != null; x = x.next)
            if (x.key.equals(key)) { x.value = value; return; }
        buckets[i] = new Node(key, value, buckets[i]);
        if (++size > buckets.length * 3 / 4) resize();
    }

    public boolean remove(String key) {
        int i = hash(key) & (buckets.length - 1);
        Node prev = null;
        for (Node x = buckets[i]; x != null; prev = x, x = x.next) {
            if (x.key.equals(key)) {
                if (prev == null) buckets[i] = x.next; else prev.next = x.next;
                size--;
                return true;
            }
        }
        return false;
    }

    public int size() { return size; }

    private void resize() {
        Node[] old = buckets;
        buckets = new Node[old.length * 2];
        for (Node head : old)
            for (Node x = head; x != null; ) {
                Node nx = x.next;
                int i = hash(x.key) & (buckets.length - 1);
                x.next = buckets[i]; buckets[i] = x;
                x = nx;
            }
    }
}
