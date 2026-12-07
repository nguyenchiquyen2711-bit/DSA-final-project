package puma.shop;

import java.util.ArrayList;
import puma.ds.Queue;
import puma.ds.Sort;
import puma.ds.StringMap;
import puma.model.Document;
import puma.search.SearchEngine;
import puma.search.SearchResult;

public final class ShopService {
    public static final class Session { public final Cart cart = new Cart(); public final ArrayList<String> wishlist = new ArrayList<>(); }
    public static final class StoreDist { public Store store; public double km; }
    public static final class Quote { public long subtotal, discount, shipping, total; public String promo = "", promoMessage; }

    public final Catalog catalog;
    public final Inventory inventory = new Inventory();
    private final Store[] stores;
    private final StringMap<Store> storeById = new StringMap<>();
    private final SearchEngine storeSearch = new SearchEngine();   // second instance of the full-text engine, for store search
    private final StringMap<Session> sessions = new StringMap<>();
    private final ArrayList<Order> orders = new ArrayList<>();
    private final StringMap<Order> orderById = new StringMap<>();
    private final Queue<Order> pending = new Queue<>();
    private int orderSeq;

    public ShopService(SearchEngine productEngine, int productCount) {
        catalog = new Catalog(productEngine);
        Product[] ps = Seed.products(productCount, 2026);
        for (Product p : ps) catalog.add(p);
        stores = Seed.stores();
        for (Store s : stores) {
            storeById.put(s.id, s);
            storeSearch.add(new Document(s.id, s.name, s.address + " " + s.city, String.join(" ", s.services)));
        }
        Seed.stock(inventory, ps, stores, 99);
    }

    public Store[] stores() { return stores; }
    public synchronized Store store(String id) { return storeById.get(id); }

    public synchronized Session session(String user) {
        Session s = sessions.get(user);
        if (s == null) { s = new Session(); sessions.put(user, s); }
        return s;
    }

    // ---------- stores ----------
    /** Stores sorted by distance from (lat,lng) – merge sort on the haversine distance. Optional text filter via the search engine. */
    public synchronized StoreDist[] nearest(double lat, double lng, String text, int n) {
        ArrayList<StoreDist> l = new ArrayList<>();
        java.util.HashSet<String> allowed = null;
        if (text != null && !text.trim().isEmpty()) {
            allowed = new java.util.HashSet<>();
            SearchResult r = storeSearch.search(text, 50);
            for (SearchResult.Hit h : r.hits) allowed.add(h.id);
        }
        for (Store s : stores) {
            if (allowed != null && !allowed.contains(s.id)) continue;
            StoreDist d = new StoreDist(); d.store = s; d.km = Store.km(lat, lng, s.lat, s.lng); l.add(d);
        }
        StoreDist[] a = l.toArray(new StoreDist[0]);
        Sort.merge(a, (x, y) -> Double.compare(x.km, y.km));
        return java.util.Arrays.copyOf(a, Math.min(n, a.length));
    }

    /** Units of sku in `size` at each store (index-aligned with stores()), WEB first as element [0]. */
    public synchronized int[] stockBySize(String sku, String size) {
        int[] out = new int[stores.length + 1];
        out[0] = inventory.get(Store.ONLINE, sku, size);
        for (int i = 0; i < stores.length; i++) out[i + 1] = inventory.get(stores[i].id, sku, size);
        return out;
    }

    // ---------- cart ----------
    private Cart.Pricing pricing() { return sku -> { Product p = catalog.get(sku); return p == null ? 0 : p.effectivePrice(); }; }

    /** @return null on success, else an error message. */
    public synchronized String cartAdd(String user, String sku, String size, int qty) {
        Product p = catalog.get(sku);
        if (p == null) return "Unknown product";
        if (!contains(p.sizes, size)) return "Please select a valid size";
        if (qty < 1) return "Quantity must be at least 1";
        Cart c = session(user).cart;
        int want = c.qty(sku, size) + qty, have = inventory.get(Store.ONLINE, sku, size);
        if (want > Cart.MAX_QTY_PER_LINE) return "Maximum " + Cart.MAX_QTY_PER_LINE + " per item";
        if (want > have) return have == 0 ? "Sold out online in size " + size : "Only " + have + " left in size " + size;
        c.set(sku, size, want);
        return null;
    }

    public synchronized String cartSet(String user, String sku, String size, int qty) {
        Cart c = session(user).cart;
        if (c.find(sku, size) == null) return "Item not in cart";
        if (qty > 0 && qty > inventory.get(Store.ONLINE, sku, size)) return "Only " + inventory.get(Store.ONLINE, sku, size) + " left in size " + size;
        c.set(sku, size, qty);
        return null;
    }

    public synchronized boolean cartUndo(String user) { return session(user).cart.undo(); }

    public synchronized String setPromo(String user, String code) {
        Cart c = session(user).cart;
        code = code == null ? "" : code.trim().toUpperCase();
        String err = Promo.check(code, c.subtotal(pricing()));
        if (err == null) c.promo = code;
        return err;
    }

    public synchronized Quote quote(String user, boolean pickup) {
        Cart c = session(user).cart;
        Quote q = new Quote();
        q.subtotal = c.subtotal(pricing());
        q.promoMessage = Promo.check(c.promo, q.subtotal);
        q.promo = q.promoMessage == null ? c.promo : "";
        q.discount = Promo.discount(q.promo, q.subtotal);
        q.shipping = q.subtotal == 0 ? 0 : Promo.shipping(q.promo, q.subtotal - q.discount, pickup);
        q.total = q.subtotal - q.discount + q.shipping;
        return q;
    }

    // ---------- wishlist ----------
    public synchronized boolean toggleWish(String user, String sku) {
        ArrayList<String> w = session(user).wishlist;
        if (w.remove(sku)) return false;
        if (catalog.get(sku) != null) w.add(sku);
        return true;
    }

    // ---------- orders ----------
    /** Reserves stock at the chosen location, snapshots prices, enqueues the order. @return error message (String) or the Order. */
    public synchronized Object checkout(String user, String customer, String phone, String address, String fulfillment) {
        Cart c = session(user).cart;
        if (c.lineCount() == 0) return "Your bag is empty";
        if (customer == null || customer.trim().isEmpty() || phone == null || phone.trim().length() < 8) return "Name and a valid phone number are required";
        boolean pickup = fulfillment != null && !fulfillment.isEmpty() && !fulfillment.equals(Store.ONLINE);
        String loc = pickup ? fulfillment : Store.ONLINE;
        if (pickup) {
            Store s = storeById.get(loc);
            if (s == null || !contains(s.services, "Click & Collect")) return "This store does not offer Click & Collect";
        } else if (address == null || address.trim().isEmpty()) return "Delivery address is required";

        ArrayList<Order.Line> lines = new ArrayList<>();
        for (Cart.Line x = c.head(); x != null; x = x.next) {
            Product p = catalog.get(x.sku);
            if (p == null) return "A product in your bag is no longer available";
            if (inventory.get(loc, x.sku, x.size) < x.qty) return p.name + " (" + x.size + ") is not available at " + (pickup ? storeById.get(loc).name : "the online warehouse");
            lines.add(new Order.Line(x.sku, p.name, x.size, x.qty, p.effectivePrice()));
        }
        Quote q = quote(user, pickup);
        for (Order.Line l : lines) inventory.take(loc, l.sku, l.size, l.qty);     // reserve
        Order o = new Order(String.format("ORD-%06d", ++orderSeq), user, customer.trim(), phone.trim(), pickup ? "" : address.trim(), loc,
                q.promo, lines.toArray(new Order.Line[0]), q.subtotal, q.discount, q.shipping, System.currentTimeMillis());
        orders.add(o); orderById.put(o.id, o); pending.enqueue(o);
        c.clear();
        return o;
    }

    public synchronized Order[] ordersOf(String user) {
        ArrayList<Order> l = new ArrayList<>();
        for (int i = orders.size() - 1; i >= 0; i--) if (orders.get(i).userId.equals(user)) l.add(orders.get(i));
        return l.toArray(new Order[0]);
    }

    public synchronized Order[] allOrders() { Order[] a = orders.toArray(new Order[0]); Sort.merge(a, (x, y) -> Long.compare(y.createdAt, x.createdAt)); return a; }
    public synchronized int pendingCount() { return pending.size(); }

    /** FIFO: confirms the oldest still-PLACED order. Cancelled orders are skipped (lazy deletion). */
    public synchronized Order processNext() {
        for (Order o = pending.dequeue(); o != null; o = pending.dequeue()) {
            if (o.status.equals(Order.PLACED)) { o.status = Order.CONFIRMED; return o; }
        }
        return null;
    }

    public synchronized String cancel(String user, String orderId) {
        Order o = orderById.get(orderId);
        if (o == null || !o.userId.equals(user)) return "Order not found";
        if (!o.status.equals(Order.PLACED)) return "Only orders that have not been confirmed can be cancelled";
        o.status = Order.CANCELLED;
        for (Order.Line l : o.lines) inventory.add(o.fulfillment, l.sku, l.size, l.qty);   // release the reservation
        return null;
    }

    private static boolean contains(String[] a, String x) { for (String s : a) if (s.equals(x)) return true; return false; }
}
