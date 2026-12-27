package puma.shop;

import puma.ds.Stack;

/**
 * Shopping cart = singly linked list of lines (sku + size + qty), plus an Undo stack.
 * Every change pushes the line's previous quantity, so undo() restores it in O(n) (list search) / O(1) (stack).
 */
public final class Cart {
    public static final int MAX_QTY_PER_LINE = 10;

    public interface Pricing { long price(String sku); }

    public static final class Line {
        public final String sku, size;
        public int qty;
        public Line next;
        Line(String sku, String size, int qty) { this.sku = sku; this.size = size; this.qty = qty; }
    }

    private static final class Action { String sku, size; int prevQty; }

    private Line head;
    private int lines;
    public String promo = "";
    private final Stack<Action> undo = new Stack<>(50);

    public int lineCount() { return lines; }
    public Line head() { return head; }
    public int undoDepth() { return undo.size(); }

    public int itemCount() { int c = 0; for (Line x = head; x != null; x = x.next) c += x.qty; return c; }

    public Line find(String sku, String size) {
        for (Line x = head; x != null; x = x.next) if (x.sku.equals(sku) && x.size.equals(size)) return x;
        return null;
    }

    public int qty(String sku, String size) { Line l = find(sku, size); return l == null ? 0 : l.qty; }

    /** Sets the quantity (0 removes the line) and records the previous quantity for Undo. */
    public void set(String sku, String size, int qty) {
        Action a = new Action(); a.sku = sku; a.size = size; a.prevQty = qty(sku, size);
        undo.push(a);
        apply(sku, size, Math.min(qty, MAX_QTY_PER_LINE));
    }

    public boolean undo() {
        Action a = undo.pop();
        if (a == null) return false;
        apply(a.sku, a.size, a.prevQty);
        return true;
    }

    /** Loads a line from the saved state without touching the undo history. */
    void restore(String sku, String size, int qty) { apply(sku, size, Math.min(qty, MAX_QTY_PER_LINE)); }

    public void clear() { head = null; lines = 0; promo = ""; while (undo.pop() != null) { } }

    private void apply(String sku, String size, int qty) {
        Line prev = null;
        for (Line x = head; x != null; prev = x, x = x.next) {
            if (!x.sku.equals(sku) || !x.size.equals(size)) continue;
            if (qty <= 0) { if (prev == null) head = x.next; else prev.next = x.next; lines--; }
            else x.qty = qty;
            return;
        }
        if (qty <= 0) return;
        Line n = new Line(sku, size, qty);          // append at the tail: lines keep insertion order
        if (head == null) head = n; else { Line t = head; while (t.next != null) t = t.next; t.next = n; }
        lines++;
    }

    public long subtotal(Pricing p) { long s = 0; for (Line x = head; x != null; x = x.next) s += x.qty * p.price(x.sku); return s; }
}
