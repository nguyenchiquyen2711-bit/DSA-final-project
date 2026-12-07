package puma.web;

import com.sun.net.httpserver.HttpServer;
import java.util.Locale;
import java.util.Map;
import puma.data.JsonLite;
import puma.search.SearchEngine;
import puma.shop.*;
import static puma.web.Server.*;

final class ShopApi {
    private ShopApi() {}

    static void register(Server srv, HttpServer s, ShopService shop) {
        srv.api(s, "/api/shop/products", (ex, q) -> products(shop, q));
        srv.api(s, "/api/shop/product", (ex, q) -> product(shop, q));
        srv.api(s, "/api/shop/suggest", (ex, q) -> suggest(shop, q));
        srv.api(s, "/api/shop/stores", (ex, q) -> stores(shop, q));
        srv.api(s, "/api/shop/cart", (ex, q) -> cart(shop, q));
        srv.api(s, "/api/shop/cart/add", (ex, q) -> cartOp(shop, q, shop.cartAdd(u(q), q.get("sku"), q.get("size"), num(q.get("qty"), 1))));
        srv.api(s, "/api/shop/cart/set", (ex, q) -> cartOp(shop, q, shop.cartSet(u(q), q.get("sku"), q.get("size"), num(q.get("qty"), 0))));
        srv.api(s, "/api/shop/cart/undo", (ex, q) -> cartOp(shop, q, shop.cartUndo(u(q)) ? null : "Nothing to undo"));
        srv.api(s, "/api/shop/cart/promo", (ex, q) -> cartOp(shop, q, shop.setPromo(u(q), q.get("code"))));
        srv.api(s, "/api/shop/wish", (ex, q) -> "{\"ok\":true,\"wished\":" + shop.toggleWish(u(q), q.getOrDefault("sku", "")) + "}");
        srv.api(s, "/api/shop/wishlist", (ex, q) -> wishlist(shop, q));
        srv.api(s, "/api/shop/checkout", (ex, q) -> checkout(shop, q, Server.body(ex)));
        srv.api(s, "/api/shop/orders", (ex, q) -> orders(shop.ordersOf(u(q)), shop));
        srv.api(s, "/api/shop/cancel", (ex, q) -> { String e = shop.cancel(u(q), q.getOrDefault("id", "")); return e == null ? ok("cancelled") : fail(e); });
        srv.api(s, "/api/shop/admin/orders", (ex, q) -> orders(shop.allOrders(), shop));
        srv.api(s, "/api/shop/admin/process", (ex, q) -> { Order o = shop.processNext(); return o == null ? fail("queue is empty") : ok("confirmed " + o.id); });
    }

    static String u(Map<String, String> q) { String u = q.getOrDefault("u", ""); return u.isEmpty() ? "guest" : u; }
    static long lng(String s, long def) { try { return Long.parseLong(s); } catch (Exception e) { return def; } }
    static double dbl(String s, double def) { try { return Double.parseDouble(s); } catch (Exception e) { return def; } }

    static String arr(String[] a) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) { if (i > 0) b.append(','); b.append(str(a[i])); }
        return b.append(']').toString();
    }

    static String prod(Product p) {
        return "{\"sku\":" + str(p.sku) + ",\"name\":" + str(p.name) + ",\"category\":" + str(p.category) + ",\"gender\":" + str(p.gender)
            + ",\"sport\":" + str(p.sport) + ",\"description\":" + str(p.description) + ",\"colors\":" + arr(p.colors) + ",\"sizes\":" + arr(p.sizes)
            + ",\"price\":" + p.price + ",\"sale\":" + p.effectivePrice() + ",\"discount\":" + p.discountPercent()
            + ",\"rating\":" + p.rating + ",\"reviews\":" + p.reviews + ",\"isNew\":" + p.isNew + "}";
    }

    static String prods(Product[] a) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) { if (i > 0) b.append(','); b.append(prod(a[i])); }
        return b.append(']').toString();
    }

    static String products(ShopService shop, Map<String, String> q) {
        Catalog.Query c = new Catalog.Query();
        c.q = q.getOrDefault("q", ""); c.category = q.getOrDefault("category", ""); c.gender = q.getOrDefault("gender", "");
        c.sport = q.getOrDefault("sport", ""); c.sort = q.getOrDefault("sort", "relevance"); c.onSaleOnly = "1".equals(q.get("sale"));
        c.minPrice = Math.max(0, lng(q.get("min"), 0)); c.maxPrice = lng(q.get("max"), c.maxPrice);
        c.page = clamp(num(q.get("page"), 1), 1, 10000); c.size = clamp(num(q.get("size"), 24), 1, 100);
        Catalog.Page p = shop.catalog.query(c);
        return "{\"total\":" + p.total + ",\"mode\":" + str(p.mode) + ",\"tookMs\":" + ms(p.nanos) + ",\"items\":" + prods(p.items) + "}";
    }

    static String product(ShopService shop, Map<String, String> q) {
        Product p = shop.catalog.get(q.getOrDefault("sku", ""));
        if (p == null) return fail("not found");
        StringBuilder st = new StringBuilder("{");
        for (int i = 0; i < p.sizes.length; i++) {
            if (i > 0) st.append(',');
            st.append(str(p.sizes[i])).append(':').append(shop.inventory.get(Store.ONLINE, p.sku, p.sizes[i]));
        }
        return "{\"ok\":true,\"product\":" + prod(p) + ",\"onlineStock\":" + st.append('}') + ",\"related\":" + prods(shop.catalog.related(p.sku, 4)) + "}";
    }

    static String suggest(ShopService shop, Map<String, String> q) {
        String text = q.getOrDefault("q", "");
        SearchEngine e = shop.catalog.engine();
        String[] terms = e.suggest(text, 6);
        Catalog.Query c = new Catalog.Query(); c.q = text; c.size = 4;
        Catalog.Page p = text.trim().isEmpty() ? new Catalog.Page() : shop.catalog.query(c);
        return "{\"terms\":" + arr(terms) + ",\"products\":" + prods(p.items) + ",\"total\":" + p.total + "}";
    }

    static String stores(ShopService shop, Map<String, String> q) {
        double lat = dbl(q.get("lat"), 10.7769), lng = dbl(q.get("lng"), 106.7009);
        String sku = q.get("sku"), size = q.get("size");
        ShopService.StoreDist[] d = shop.nearest(lat, lng, q.getOrDefault("q", ""), 20);
        StringBuilder b = new StringBuilder("{\"stores\":[");
        for (int i = 0; i < d.length; i++) {
            Store s = d[i].store;
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(str(s.id)).append(",\"name\":").append(str(s.name)).append(",\"city\":").append(str(s.city))
             .append(",\"address\":").append(str(s.address)).append(",\"phone\":").append(str(s.phone)).append(",\"hours\":").append(str(s.hours))
             .append(",\"lat\":").append(s.lat).append(",\"lng\":").append(s.lng).append(",\"services\":").append(arr(s.services))
             .append(",\"km\":").append(String.format(Locale.ROOT, "%.1f", d[i].km));
            if (sku != null && size != null) b.append(",\"stock\":").append(shop.inventory.get(s.id, sku, size));
            b.append('}');
        }
        return b.append("]}").toString();
    }

    static String cart(ShopService shop, Map<String, String> q) {
        String user = u(q);
        Cart c = shop.session(user).cart;
        boolean pickup = "1".equals(q.get("pickup"));
        ShopService.Quote z = shop.quote(user, pickup);
        StringBuilder b = new StringBuilder("{\"ok\":true,\"items\":[");
        boolean first = true;
        for (Cart.Line l = c.head(); l != null; l = l.next) {
            Product p = shop.catalog.get(l.sku);
            if (p == null) continue;
            if (!first) b.append(','); first = false;
            b.append("{\"product\":").append(prod(p)).append(",\"size\":").append(str(l.size)).append(",\"qty\":").append(l.qty)
             .append(",\"line\":").append(l.qty * p.effectivePrice()).append('}');
        }
        return b.append("],\"count\":").append(c.itemCount()).append(",\"undo\":").append(c.undoDepth())
         .append(",\"promo\":").append(str(z.promo)).append(",\"subtotal\":").append(z.subtotal).append(",\"discount\":").append(z.discount)
         .append(",\"shipping\":").append(z.shipping).append(",\"total\":").append(z.total)
         .append(",\"freeShipAt\":").append(Promo.FREE_SHIP_THRESHOLD).append('}').toString();
    }

    static String cartOp(ShopService shop, Map<String, String> q, String err) {
        String c = cart(shop, q);
        return err == null ? c : "{\"ok\":false,\"message\":" + str(err) + "," + c.substring(c.indexOf("\"items\""));
    }

    static String wishlist(ShopService shop, Map<String, String> q) {
        java.util.ArrayList<Product> l = new java.util.ArrayList<>();
        for (String sku : shop.session(u(q)).wishlist) { Product p = shop.catalog.get(sku); if (p != null) l.add(p); }
        return "{\"items\":" + prods(l.toArray(new Product[0])) + "}";
    }

    static String checkout(ShopService shop, Map<String, String> q, String body) {
        Map<String, String> j = JsonLite.parseObject(body);
        if (j == null) return fail("invalid JSON");
        Object r = shop.checkout(u(q), j.get("name"), j.get("phone"), j.get("address"), j.get("fulfillment"));
        if (r instanceof String) return fail((String) r);
        return "{\"ok\":true,\"order\":" + order((Order) r, shop) + "}";
    }

    static String order(Order o, ShopService shop) {
        StringBuilder b = new StringBuilder("{\"id\":").append(str(o.id)).append(",\"status\":").append(str(o.status))
            .append(",\"customer\":").append(str(o.customer)).append(",\"createdAt\":").append(o.createdAt).append(",\"pickup\":").append(o.pickup());
        Store s = o.pickup() ? shop.store(o.fulfillment) : null;
        b.append(",\"where\":").append(str(s == null ? "Home delivery: " + o.address : "Pick up at " + s.name))
         .append(",\"subtotal\":").append(o.subtotal).append(",\"discount\":").append(o.discount).append(",\"shipping\":").append(o.shipping)
         .append(",\"total\":").append(o.total).append(",\"promo\":").append(str(o.promo)).append(",\"lines\":[");
        for (int i = 0; i < o.lines.length; i++) {
            Order.Line l = o.lines[i];
            if (i > 0) b.append(',');
            b.append("{\"name\":").append(str(l.name)).append(",\"size\":").append(str(l.size)).append(",\"qty\":").append(l.qty).append(",\"unit\":").append(l.unit).append('}');
        }
        return b.append("]}").toString();
    }

    static String orders(Order[] a, ShopService shop) {
        StringBuilder b = new StringBuilder("{\"pending\":").append(shop.pendingCount()).append(",\"orders\":[");
        for (int i = 0; i < a.length; i++) { if (i > 0) b.append(','); b.append(order(a[i], shop)); }
        return b.append("]}").toString();
    }
}
