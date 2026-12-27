package puma.ds;

/**
 * AVL tree (self-balancing BST) with long keys. Used for price-range queries: key = price * 100000 + productSlot,
 * so equal prices never collide. insert/remove O(log n), range(lo,hi) O(log n + m).
 */
public final class Avl {
    private static final class Node {
        final long key; final int val; int h = 1; Node l, r;
        Node(long k, int v) { key = k; val = v; }
    }

    private Node root;
    private int size;

    public int size() { return size; }
    private static int h(Node x) { return x == null ? 0 : x.h; }
    private static void fix(Node x) { x.h = 1 + Math.max(h(x.l), h(x.r)); }
    private static int bal(Node x) { return h(x.l) - h(x.r); }

    private static Node rotR(Node y) { Node x = y.l; y.l = x.r; x.r = y; fix(y); fix(x); return x; }
    private static Node rotL(Node x) { Node y = x.r; x.r = y.l; y.l = x; fix(x); fix(y); return y; }

    private static Node rebalance(Node x) {
        fix(x);
        int b = bal(x);
        if (b > 1) { if (bal(x.l) < 0) x.l = rotL(x.l); return rotR(x); }
        if (b < -1) { if (bal(x.r) > 0) x.r = rotR(x.r); return rotL(x); }
        return x;
    }

    public void insert(long key, int val) { root = ins(root, key, val); }

    private Node ins(Node x, long k, int v) {
        if (x == null) { size++; return new Node(k, v); }
        if (k < x.key) x.l = ins(x.l, k, v); else if (k > x.key) x.r = ins(x.r, k, v); else return x;
        return rebalance(x);
    }

    public void remove(long key) { root = del(root, key); }

    private Node del(Node x, long k) {
        if (x == null) return null;
        if (k < x.key) x.l = del(x.l, k);
        else if (k > x.key) x.r = del(x.r, k);
        else {
            size--;
            if (x.l == null) return x.r;
            if (x.r == null) return x.l;
            Node m = x.r; while (m.l != null) m = m.l;      // in-order successor
            Node nx = new Node(m.key, m.val);
            nx.l = x.l; nx.r = delMin(x.r);
            x = nx;
        }
        return rebalance(x);
    }

    private Node delMin(Node x) {
        if (x.l == null) return x.r;
        x.l = delMin(x.l);
        return rebalance(x);
    }

    /** Appends the values of all keys in [lo, hi] in ascending key order. */
    public void range(long lo, long hi, IntList out) { walk(root, lo, hi, out); }

    private void walk(Node x, long lo, long hi, IntList out) {
        if (x == null) return;
        if (lo < x.key) walk(x.l, lo, hi, out);
        if (lo <= x.key && x.key <= hi) out.add(x.val);
        if (hi > x.key) walk(x.r, lo, hi, out);
    }

    public int height() { return h(root); }

    /** Test helper: true when every node satisfies |balance| <= 1 and BST order holds. */
    public boolean valid() { return check(root, Long.MIN_VALUE, Long.MAX_VALUE); }
    private boolean check(Node x, long lo, long hi) {
        if (x == null) return true;
        if (x.key < lo || x.key > hi || Math.abs(bal(x)) > 1) return false;
        return check(x.l, lo, x.key - 1) && check(x.r, x.key + 1, hi);
    }
}
