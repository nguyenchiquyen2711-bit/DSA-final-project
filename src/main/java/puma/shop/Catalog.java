package puma.shop;

import puma.ds.*;
import puma.model.Document;
import puma.search.SearchEngine;
import puma.search.SearchResult;

/**
 * Product catalogue. Reuses the full-text engine for the search box and adds:
 *  - hash map sku -> slot,  - AVL tree on price for range filters,  - merge sort for price/rating/newest.
 */
public final class Catalog {
    public static final class Query {
        public String q = "", category = "", gender = "", sport = "", sort = "relevance";
        public long minPrice = 0, maxPrice = Long.MAX_VALUE / 200000;
        public boolean onSaleOnly;
        /** Only products whose isNew flag is true (the "Mới về" page). */
        public boolean newOnly;
        public int page = 1, size = 24;
    }

    public static final class Page {
        public Product[] items = new Product[0];
        public int total;
        public long nanos;
        public String mode;      // "search" or "browse"
    }

    private Product[] products = new Product[1024];
    private int slots, alive;
    private final StringIntMap bySku = new StringIntMap();
    private final Avl byPrice = new Avl();
    private final SearchEngine engine;

    public Catalog(SearchEngine engine) { this.engine = engine; }

    public int size() { return alive; }
    public int height() { return byPrice.height(); }
    public boolean treeValid() { return byPrice.valid(); }
    public SearchEngine engine() { return engine; }

    private static long key(Product p) { return p.effectivePrice() * 100000L + p.slot; }

    private static Document toDoc(Product p) {
        StringBuilder body = new StringBuilder(p.description).append(' ').append(p.category).append(' ')
                .append(p.gender).append(' ').append(p.sport);
        for (String c : p.colors) body.append(' ').append(c);
        return new Document(p.sku, p.name, p.category + " " + p.gender + " " + p.sport, body.toString());
    }

    public synchronized boolean add(Product p) {
        if (p.sku.isEmpty() || bySku.get(p.sku) >= 0) return false;
        if (slots == products.length) products = java.util.Arrays.copyOf(products, slots * 2);
        p.slot = slots; products[slots] = p; bySku.put(p.sku, slots++); alive++;
        byPrice.insert(key(p), p.slot);
        engine.add(toDoc(p));
        return true;
    }

    public synchronized Product get(String sku) { int s = bySku.get(sku); return s < 0 ? null : products[s]; }

    /** Changes the sale price; the AVL tree entry is removed and re-inserted under its new key. */
    public synchronized boolean setSalePrice(String sku, long sale) {
        Product p = get(sku);
        if (p == null || sale < 0) return false;
        byPrice.remove(key(p));
        p.salePrice = sale;
        byPrice.insert(key(p), p.slot);
        return true;
    }

    public synchronized boolean remove(String sku) {
        Product p = get(sku);
        if (p == null) return false;
        byPrice.remove(key(p)); bySku.remove(sku); products[p.slot] = null; alive--;
        engine.delete(sku);
        return true;
    }

    public synchronized Product[] all() {
        Product[] out = new Product[alive]; int n = 0;
        for (int i = 0; i < slots; i++) if (products[i] != null) out[n++] = products[i];
        return out;
    }

    // ---------- listing: search / browse + filters + sort + paging ----------
    public synchronized Page query(Query q) {
        long t0 = System.nanoTime();
        Page pg = new Page();
        boolean searching = !q.q.trim().isEmpty();
        pg.mode = searching ? "search" : "browse";
        java.util.ArrayList<Product> cand = new java.util.ArrayList<>();
        if (searching) {
            SearchResult r = engine.search(q.q, Math.max(1, engine.store().alive()));          // relevance order from the inverted index
            for (SearchResult.Hit h : r.hits) { Product p = get(h.id); if (p != null && accept(p, q)) cand.add(p); }
        } else {
            IntList ids = new IntList();
            byPrice.range(q.minPrice * 100000L, q.maxPrice * 100000L + 99999L, ids);   // O(log n + m)
            for (int i = 0; i < ids.size(); i++) { Product p = products[ids.get(i)]; if (p != null && accept(p, q)) cand.add(p); }
        }
        Product[] arr = cand.toArray(new Product[0]);
        Sort.merge(arr, comparator(q.sort, searching));
        pg.total = arr.length;
        int from = Math.min(arr.length, Math.max(0, (q.page - 1) * q.size)), to = Math.min(arr.length, from + q.size);
        pg.items = java.util.Arrays.copyOfRange(arr, from, to);
        pg.nanos = System.nanoTime() - t0;
        return pg;
    }

    private static boolean accept(Product p, Query q) {
        long pr = p.effectivePrice();
        if (pr < q.minPrice || pr > q.maxPrice) return false;
        if (!q.category.isEmpty() && !p.category.equalsIgnoreCase(q.category)) return false;
        if (!q.sport.isEmpty() && !p.sport.equalsIgnoreCase(q.sport)) return false;
        if (!q.gender.isEmpty() && !(p.gender.equalsIgnoreCase(q.gender) || p.gender.equals("Unisex"))) return false;
        if (q.newOnly && !p.isNew) return false;
        return !q.onSaleOnly || p.discountPercent() > 0;
    }

    private static java.util.Comparator<Product> comparator(String sort, boolean searching) {
        switch (sort) {
            case "price_asc": return (a, b) -> Long.compare(a.effectivePrice(), b.effectivePrice());
            case "price_desc": return (a, b) -> Long.compare(b.effectivePrice(), a.effectivePrice());
            case "rating": return (a, b) -> a.rating != b.rating ? Double.compare(b.rating, a.rating) : Integer.compare(b.reviews, a.reviews);
            case "newest": return (a, b) -> Integer.compare(b.releaseRank, a.releaseRank);
            default:       // relevance keeps the engine order for searches; browse falls back to popularity
                return searching ? (a, b) -> 0 : (a, b) -> Integer.compare(b.reviews, a.reviews);
        }
    }

    /** "You may also like": same category, price within +-25%, best rated first (AVL range query). */
    public synchronized Product[] related(String sku, int n) {
        Product p = get(sku);
        if (p == null) return new Product[0];
        IntList ids = new IntList();
        long lo = p.effectivePrice() * 3 / 4, hi = p.effectivePrice() * 5 / 4;
        byPrice.range(lo * 100000L, hi * 100000L + 99999L, ids);
        java.util.ArrayList<Product> c = new java.util.ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            Product x = products[ids.get(i)];
            if (x != null && x != p && x.category.equals(p.category) && (x.gender.equals(p.gender) || x.gender.equals("Unisex"))) c.add(x);
        }
        Product[] arr = c.toArray(new Product[0]);
        Sort.merge(arr, comparator("rating", false));
        return java.util.Arrays.copyOf(arr, Math.min(n, arr.length));
    }
}
