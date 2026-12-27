package puma.shop;

import java.util.ArrayList;
import puma.ds.Queue;
import puma.ds.Sort;
import puma.ds.StringMap;
import puma.model.Document;
import puma.search.SearchEngine;
import puma.search.SearchResult;

/** Facade for the shop layer: catalogue, stores, stock, carts, wishlists, orders. All methods are synchronized. */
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
    private final ArrayList<String> sessionUsers = new ArrayList<>();   // every user id that ever had a session (to save them)
    private java.nio.file.Path stateFile;
    private Accounts accounts;
    private Reviews reviews;
    private boolean dirty;

    /** Backward-compatible constructor for tests and deterministic sample generation. */
    public ShopService(SearchEngine productEngine, int productCount) {
        this(productEngine, Seed.products(productCount, 2026));
    }

    /** Builds the shop from a fixed product array loaded from the JSONL catalogue. */
    public ShopService(SearchEngine productEngine, Product[] products) {
        catalog = new Catalog(productEngine);
        Product[] ps = products == null ? new Product[0] : products;
        for (Product p : ps) {
            if (!catalog.add(p)) throw new IllegalArgumentException("Duplicate or invalid product SKU: " + p.sku);
        }
        stores = Seed.stores();
        for (Store s : stores) {
            storeById.put(s.id, s);
            storeSearch.add(new Document(s.id, s.name, s.address + " " + s.city, String.join(" ", s.services)));
        }
        // Store stock remains deterministic sample inventory; the product catalogue is read from JSONL.
        Seed.stock(inventory, ps, stores, 99);
    }

    public Store[] stores() { return stores; }
    public synchronized Store store(String id) { return storeById.get(id); }

    public synchronized Session session(String user) {
        Session s = sessions.get(user);
        if (s == null) { s = new Session(); sessions.put(user, s); sessionUsers.add(user); }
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
        if (p == null) return "Không tìm thấy sản phẩm.";
        if (!contains(p.sizes, size)) return "Vui lòng chọn kích cỡ hợp lệ.";
        if (qty < 1) return "Số lượng phải lớn hơn 0.";
        Cart c = session(user).cart;
        int want = c.qty(sku, size) + qty, have = inventory.get(Store.ONLINE, sku, size);
        if (want > Cart.MAX_QTY_PER_LINE) return "Mỗi sản phẩm được mua tối đa " + Cart.MAX_QTY_PER_LINE + " đơn vị.";
        if (want > have) return have == 0 ? "Kích cỡ " + size + " đã hết hàng trực tuyến." : "Kích cỡ " + size + " chỉ còn " + have + " sản phẩm.";
        c.set(sku, size, want);
        changed();
        return null;
    }

    public synchronized String cartSet(String user, String sku, String size, int qty) {
        Cart c = session(user).cart;
        if (c.find(sku, size) == null) return "Sản phẩm không có trong giỏ hàng.";
        if (qty > 0 && qty > inventory.get(Store.ONLINE, sku, size)) return "Kích cỡ " + size + " chỉ còn " + inventory.get(Store.ONLINE, sku, size) + " sản phẩm.";
        c.set(sku, size, qty);
        changed();
        return null;
    }

    public synchronized boolean cartUndo(String user) { boolean r = session(user).cart.undo(); if (r) changed(); return r; }

    public synchronized String setPromo(String user, String code) {
        Cart c = session(user).cart;
        code = code == null ? "" : code.trim().toUpperCase();
        String err = Promo.check(code, c.subtotal(pricing()));
        if (err == null) { c.promo = code; changed(); }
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
        changed();
        if (w.remove(sku)) return false;
        if (catalog.get(sku) != null) w.add(sku);
        return true;
    }

    // ---------- orders ----------
    /** Reserves stock at the chosen location, snapshots prices, enqueues the order. @return error message or null (order via lastOrder). */
    public synchronized Object checkout(String user, String customer, String phone, String address, String fulfillment) {
        return checkout(user, customer, phone, address, fulfillment, null);
    }

    /** payment: cod, bank or card for delivery; store, bank or card for pickup (null = the default for that way of receiving). */
    public synchronized Object checkout(String user, String customer, String phone, String address, String fulfillment, String payment) {
        Cart c = session(user).cart;
        if (c.lineCount() == 0) return "Giỏ hàng đang trống.";
        if (customer == null || customer.trim().isEmpty() || phone == null || phone.trim().length() < 8) return "Vui lòng nhập họ tên và số điện thoại hợp lệ.";
        boolean pickup = fulfillment != null && !fulfillment.isEmpty() && !fulfillment.equals(Store.ONLINE);
        String loc = pickup ? fulfillment : Store.ONLINE;
        if (pickup) {
            Store s = storeById.get(loc);
            if (s == null || !contains(s.services, "Click & Collect")) return "Cửa hàng này không hỗ trợ nhận hàng tại cửa hàng.";
        } else if (address == null || address.trim().isEmpty()) return "Vui lòng nhập địa chỉ giao hàng.";

        String pay = payment == null || payment.isEmpty() ? (pickup ? "store" : "cod") : payment;
        if (!(pay.equals("bank") || pay.equals("card") || pay.equals(pickup ? "store" : "cod"))) return "Phương thức thanh toán không phù hợp với cách nhận hàng.";

        ArrayList<Order.Line> lines = new ArrayList<>();
        for (Cart.Line x = c.head(); x != null; x = x.next) {
            Product p = catalog.get(x.sku);
            if (p == null) return "Một sản phẩm trong giỏ hàng hiện không còn kinh doanh.";
            if (inventory.get(loc, x.sku, x.size) < x.qty) return p.name + " (kích cỡ " + x.size + ") không đủ hàng tại " + (pickup ? storeById.get(loc).name : "kho trực tuyến") + ".";
            lines.add(new Order.Line(x.sku, p.name, x.size, x.qty, p.effectivePrice()));
        }
        Quote q = quote(user, pickup);
        for (Order.Line l : lines) inventory.take(loc, l.sku, l.size, l.qty);     // reserve
        Order o = new Order(String.format("ORD-%06d", ++orderSeq), user, customer.trim(), phone.trim(), pickup ? "" : address.trim(), loc,
                q.promo, lines.toArray(new Order.Line[0]), q.subtotal, q.discount, q.shipping, System.currentTimeMillis(), pay);
        orders.add(o); orderById.put(o.id, o); pending.enqueue(o);
        c.clear();
        changed();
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
            if (o.status.equals(Order.PLACED)) { o.status = Order.CONFIRMED; changed(); return o; }
        }
        return null;
    }

    public synchronized String cancel(String user, String orderId) {
        Order o = orderById.get(orderId);
        if (o == null || !o.userId.equals(user)) return "Không tìm thấy đơn hàng.";
        if (!o.status.equals(Order.PLACED)) return "Chỉ có thể huỷ đơn hàng đang ở trạng thái chờ xác nhận.";
        o.status = Order.CANCELLED;
        for (Order.Line l : o.lines) inventory.add(o.fulfillment, l.sku, l.size, l.qty);   // release the reservation
        changed();
        return null;
    }

    // ---------- accounts and persistence ----------
    /** Marks the state as modified; the background saver writes it within half a second. */
    public synchronized void touch() { dirty = true; }
    private void changed() { dirty = true; }

    /** Moves a guest's cart and wishlist into an account after login or registration. */
    public synchronized void adoptGuest(String guest, String account) {
        if (guest == null || guest.isEmpty() || guest.startsWith("acc_") || guest.equals(account)) return;
        Session g = sessions.get(guest);
        if (g == null) return;
        for (Cart.Line x = g.cart.head(); x != null; x = x.next) cartAdd(account, x.sku, x.size, x.qty);
        ArrayList<String> w = session(account).wishlist;
        for (String sku : g.wishlist) if (!w.contains(sku)) w.add(sku);
        g.cart.clear();
        g.wishlist.clear();
        changed();
    }

    /** Loads the saved state (if any) and keeps saving every change to `file` in the background. */
    public synchronized void persistTo(java.nio.file.Path file, Accounts accounts, Reviews reviews) {
        this.stateFile = file; this.accounts = accounts; this.reviews = reviews;
        load();
        Thread saver = new Thread(() -> {
            while (true) {
                try { Thread.sleep(500); } catch (InterruptedException e) { return; }
                flush();
            }
        }, "shop-state-saver");
        saver.setDaemon(true);
        saver.start();
        Runtime.getRuntime().addShutdownHook(new Thread(this::flush));
    }

    /** Writes the state now if something changed (temp file first, then rename, so a crash never leaves half a file). */
    public synchronized void flush() {
        if (stateFile == null || !dirty) return;
        dirty = false;
        try {
            java.nio.file.Files.createDirectories(stateFile.toAbsolutePath().getParent());
            java.nio.file.Path tmp = stateFile.resolveSibling(stateFile.getFileName() + ".tmp");
            java.nio.file.Files.write(tmp, dump().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.move(tmp, stateFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) { dirty = true; System.err.println("Could not save shop state: " + e.getMessage()); }
    }

    private String dump() {
        StringBuilder b = new StringBuilder("PUMA-STATE 1\nSEQ\t").append(orderSeq).append('\n');
        for (String user : sessionUsers) {
            Session s = sessions.get(user);
            for (Cart.Line x = s.cart.head(); x != null; x = x.next)
                b.append("CART\t").append(Tsv.esc(user)).append('\t').append(Tsv.esc(s.cart.promo)).append('\t').append(x.sku).append('\t').append(Tsv.esc(x.size)).append('\t').append(x.qty).append('\n');
            for (String sku : s.wishlist) b.append("WISH\t").append(Tsv.esc(user)).append('\t').append(sku).append('\n');
        }
        for (Order o : orders) {
            for (Order.Line l : o.lines)
                b.append("OLINE\t").append(o.id).append('\t').append(l.sku).append('\t').append(Tsv.esc(l.name)).append('\t').append(Tsv.esc(l.size)).append('\t').append(l.qty).append('\t').append(l.unit).append('\n');
            b.append("ORDER\t").append(o.id).append('\t').append(Tsv.esc(o.userId)).append('\t').append(Tsv.esc(o.customer)).append('\t').append(Tsv.esc(o.phone)).append('\t')
             .append(Tsv.esc(o.address)).append('\t').append(Tsv.esc(o.fulfillment)).append('\t').append(Tsv.esc(o.promo)).append('\t').append(o.subtotal).append('\t').append(o.discount).append('\t')
             .append(o.shipping).append('\t').append(o.createdAt).append('\t').append(o.status).append('\t').append(o.payment).append('\n');
        }
        if (accounts != null) accounts.dump(b);
        if (reviews != null) reviews.dump(b);
        return b.toString();
    }

    private void load() {
        if (!java.nio.file.Files.isRegularFile(stateFile)) return;
        java.util.HashMap<String, ArrayList<Order.Line>> lines = new java.util.HashMap<>();
        int bad = 0;
        try {
            for (String line : java.nio.file.Files.readAllLines(stateFile, java.nio.charset.StandardCharsets.UTF_8)) {
                String[] f = line.split("\t", -1);
                try {
                    switch (f[0]) {
                        case "SEQ": orderSeq = Integer.parseInt(f[1]); break;
                        case "CART": {
                            Session s = session(Tsv.unesc(f[1]));
                            if (catalog.get(f[3]) != null) { s.cart.promo = Tsv.unesc(f[2]); s.cart.restore(f[3], Tsv.unesc(f[4]), Integer.parseInt(f[5])); }
                            break;
                        }
                        case "WISH": {
                            ArrayList<String> w = session(Tsv.unesc(f[1])).wishlist;
                            if (catalog.get(f[2]) != null && !w.contains(f[2])) w.add(f[2]);
                            break;
                        }
                        case "OLINE": lines.computeIfAbsent(f[1], k -> new ArrayList<>()).add(new Order.Line(f[2], Tsv.unesc(f[3]), Tsv.unesc(f[4]), Integer.parseInt(f[5]), Long.parseLong(f[6]))); break;
                        case "ORDER": {
                            ArrayList<Order.Line> ls = lines.remove(f[1]);
                            Order o = new Order(f[1], Tsv.unesc(f[2]), Tsv.unesc(f[3]), Tsv.unesc(f[4]), Tsv.unesc(f[5]), Tsv.unesc(f[6]), Tsv.unesc(f[7]),
                                    ls == null ? new Order.Line[0] : ls.toArray(new Order.Line[0]), Long.parseLong(f[8]), Long.parseLong(f[9]), Long.parseLong(f[10]), Long.parseLong(f[11]), f[13]);
                            o.status = f[12];
                            orders.add(o);
                            orderById.put(o.id, o);
                            break;
                        }
                        case "USER": if (accounts != null) accounts.load(f); break;
                        case "REVIEW": if (reviews != null) reviews.load(f); break;
                        default: break;
                    }
                } catch (RuntimeException e) { bad++; }
            }
        } catch (java.io.IOException e) { System.err.println("Could not read shop state: " + e.getMessage()); return; }
        // what is derived from the orders is rebuilt: the FIFO queue of waiting orders and the reserved stock
        for (Order o : orders) {
            if (o.status.equals(Order.PLACED)) pending.enqueue(o);
            if (!o.status.equals(Order.CANCELLED)) for (Order.Line l : o.lines) inventory.take(o.fulfillment, l.sku, l.size, l.qty);
        }
        System.out.println("shop state: " + orders.size() + " orders restored from " + stateFile + (bad > 0 ? " (" + bad + " unreadable lines skipped)" : ""));
    }

    private static boolean contains(String[] a, String x) { for (String s : a) if (s.equals(x)) return true; return false; }
}
