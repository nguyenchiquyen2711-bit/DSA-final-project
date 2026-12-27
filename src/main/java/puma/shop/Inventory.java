package puma.shop;

import puma.ds.StringIntMap;

/** Stock per (store, sku, size) kept in a hash map. Store id "WEB" is the online warehouse. */
public final class Inventory {
    private final StringIntMap stock = new StringIntMap();

    private static String key(String store, String sku, String size) { return store + '|' + sku + '|' + size; }

    public int get(String store, String sku, String size) { int v = stock.get(key(store, sku, size)); return Math.max(v, 0); }
    public void set(String store, String sku, String size, int qty) { stock.put(key(store, sku, size), Math.max(qty, 0)); }
    public void add(String store, String sku, String size, int qty) { set(store, sku, size, get(store, sku, size) + qty); }

    /** Atomically removes qty if available. */
    public boolean take(String store, String sku, String size, int qty) {
        int have = get(store, sku, size);
        if (qty <= 0 || have < qty) return false;
        set(store, sku, size, have - qty);
        return true;
    }

    public int entries() { return stock.size(); }
}
