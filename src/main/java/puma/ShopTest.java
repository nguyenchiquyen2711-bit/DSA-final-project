package puma;

import java.util.*;
import puma.data.SampleProducts;
import puma.ds.*;
import puma.search.SearchEngine;
import puma.shop.*;

/** Tests for the shop layer, grouped by part. Run: java -cp out puma.ShopTest */
public final class ShopTest {
    static int pass, fail;
    static void check(boolean ok, String name) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    public static void main(String[] a) throws Exception {
        part1Structures();
        part1Catalog();
        part2Stores();
        part3Cart();
        part4Orders();
        part5NewArrivals();
        part6Accounts();
        part7Persistence();
        System.out.println("shop tests passed " + pass + ", failed " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    // ---------- PART 6: accounts ----------
    static void part6Accounts() {
        Accounts a = new Accounts("admin-pass");
        Object r = a.register("An", "an@example.com", "secret1");
        check(r instanceof Accounts.Auth, "đăng ký thành công");
        check(a.register("An2", "AN@example.com", "secret1") instanceof String, "email trùng (không phân biệt hoa thường) bị từ chối");
        check(a.register("B", "bad", "secret1") instanceof String && a.register("B", "b@example.com", "123") instanceof String, "email và mật khẩu không hợp lệ bị từ chối");
        check(a.login("an@example.com", "wrong") instanceof String, "sai mật khẩu bị từ chối");
        Object ok = a.login("AN@example.com", "secret1");
        check(ok instanceof Accounts.Auth && a.user(((Accounts.Auth) ok).token).email.equals("an@example.com"), "đăng nhập mở phiên hợp lệ");
        Accounts.Auth ad = (Accounts.Auth) a.login("admin", "admin-pass");
        check(ad.user.role.equals("admin") && a.user("not-a-token") == null && a.user(null) == null, "tài khoản quản trị, token giả bị từ chối");
        a.logout(((Accounts.Auth) ok).token);
        check(a.user(((Accounts.Auth) ok).token) == null, "đăng xuất huỷ phiên");
        for (int i = 0; i < 5; i++) a.login("an@example.com", "x" + i);
        check(a.login("an@example.com", "secret1") instanceof String, "khoá tạm sau 5 lần sai");
    }

    // ---------- PART 7: persistence (the state survives a restart) ----------
    static void part7Persistence() throws Exception {
        java.nio.file.Path f = java.nio.file.Files.createTempFile("shop-state", ".txt");
        try {
            ShopService s1 = new ShopService(new SearchEngine(), 200);
            Accounts a1 = new Accounts("pw1234");
            Reviews rv1 = new Reviews();
            s1.persistTo(f, a1, rv1);
            Product p = null; String size = null;
            for (Product x : s1.catalog.all()) { for (String z : x.sizes) if (p == null && s1.inventory.get(Store.ONLINE, x.sku, z) >= 5) { p = x; size = z; } }
            check(p != null && s1.cartAdd("u1", p.sku, size, 2) == null && s1.toggleWish("u1", p.sku), "dựng giỏ hàng và yêu thích");
            Object o = s1.checkout("u1", "Nguyễn Văn A", "0901234567", "12 Lê Lợi\tQ1", "WEB", "card");
            check(o instanceof Order && ((Order) o).payment.equals("card"), "đặt hàng với phương thức thẻ");
            check(s1.checkout("u1", "A", "0901234567", "x", "WEB", "card") instanceof String, "giỏ trống thì không đặt được hàng");
            check(s1.cartAdd("u1", p.sku, size, 1) == null, "dựng giỏ mới sau khi đặt");
            s1.cartAdd("u2", p.sku, size, 1);
            Object bad = s1.checkout("u2", "A", "0901234567", "x", "WEB", "store");
            check(bad instanceof String && ((String) bad).contains("Phương thức thanh toán"), "thanh toán tại cửa hàng không dùng cho giao tận nơi");
            a1.register("An", "an@example.com", "secret1");
            rv1.add(p.sku, "acc_x", "An", 5, "Rất tốt\nđúng size");
            int stockAfter = s1.inventory.get(Store.ONLINE, p.sku, size);
            s1.touch();
            s1.flush();

            ShopService s2 = new ShopService(new SearchEngine(), 200);
            Accounts a2 = new Accounts("pw1234");
            Reviews rv2 = new Reviews();
            s2.persistTo(f, a2, rv2);
            Order[] mine = s2.ordersOf("u1");
            check(mine.length == 1 && mine[0].customer.equals("Nguyễn Văn A") && mine[0].address.equals("12 Lê Lợi\tQ1") && mine[0].payment.equals("card"), "đơn hàng khôi phục đủ các trường");
            check(mine[0].status.equals(Order.PLACED) && s2.pendingCount() == 1, "hàng đợi dựng lại từ đơn đang chờ");
            check(s2.session("u1").cart.qty(p.sku, size) == 1 && s2.session("u1").wishlist.contains(p.sku), "giỏ hàng và yêu thích khôi phục");
            check(s2.inventory.get(Store.ONLINE, p.sku, size) == stockAfter, "tồn kho khôi phục khớp");
            check(a2.login("an@example.com", "secret1") instanceof Accounts.Auth, "tài khoản khôi phục, mật khẩu vẫn đúng");
            check(rv2.list(p.sku).length == 1 && rv2.list(p.sku)[0].text.equals("Rất tốt\nđúng size"), "đánh giá khôi phục");
            check(s2.cancel("u1", mine[0].id) == null && s2.inventory.get(Store.ONLINE, p.sku, size) == stockAfter + 2, "huỷ đơn sau khi khôi phục trả lại kho");
            s2.adoptGuest("u1", "acc_test");
            check(s2.session("acc_test").cart.qty(p.sku, size) == 1 && s2.session("u1").cart.lineCount() == 0, "giỏ hàng khách chuyển sang tài khoản");
            s2.flush();
        } finally { java.nio.file.Files.deleteIfExists(f); }
    }

    // ---------- PART 1: data structures + product catalogue ----------
    static void part1Structures() {
        Random r = new Random(1);
        Avl t = new Avl();
        TreeMap<Long, Integer> ref = new TreeMap<>();
        for (int i = 0; i < 5000; i++) { long k = r.nextInt(100000); t.insert(k, i); ref.putIfAbsent(k, i); }
        check(t.valid() && t.size() == ref.size(), "AVL valid after inserts");
        check(t.height() <= 1.45 * (Math.log(t.size() + 2) / Math.log(2)), "AVL height is O(log n)");
        for (int i = 0; i < 3000; i++) { long k = r.nextInt(100000); t.remove(k); ref.remove(k); }
        check(t.valid() && t.size() == ref.size(), "AVL valid after removals");
        boolean same = true;
        for (int i = 0; i < 200; i++) {
            long lo = r.nextInt(100000), hi = lo + r.nextInt(20000);
            IntList out = new IntList(); t.range(lo, hi, out);
            List<Integer> exp = new ArrayList<>(ref.subMap(lo, true, hi, true).values());
            if (out.size() != exp.size()) { same = false; break; }
            for (int j = 0; j < out.size(); j++) if (out.get(j) != exp.get(j)) same = false;
        }
        check(same, "AVL range query equals TreeMap.subMap");

        Integer[] arr = new Integer[1000];
        for (int i = 0; i < arr.length; i++) arr[i] = r.nextInt(50) * 1000 + i;      // low digits keep original order
        Integer[] copy = arr.clone();
        Sort.merge(arr, (x, y) -> Integer.compare(x / 1000, y / 1000));
        Arrays.sort(copy, (x, y) -> Integer.compare(x / 1000, y / 1000));          // JDK sort is stable too
        check(Arrays.equals(arr, copy), "merge sort is stable and correct");

        StringMap<Integer> m = new StringMap<>();
        for (int i = 0; i < 5000; i++) m.put("k" + i, i);
        m.remove("k7");
        check(m.get("k4999") == 4999 && m.get("k7") == null && m.size() == 4999, "StringMap put/get/remove/resize");

        puma.ds.Stack<Integer> st = new puma.ds.Stack<>(3);
        st.push(1); st.push(2); st.push(3); st.push(4);
        check(st.pop() == 4 && st.pop() == 3 && st.pop() == 2 && st.pop() == null, "bounded stack keeps newest 3");
        puma.ds.Queue<Integer> q = new puma.ds.Queue<>();
        for (int i = 0; i < 40; i++) q.enqueue(i);
        for (int i = 0; i < 10; i++) q.dequeue();
        for (int i = 40; i < 60; i++) q.enqueue(i);
        boolean fifo = true;
        for (int i = 10; i < 60; i++) if (q.dequeue() != i) fifo = false;
        check(fifo && q.dequeue() == null, "circular queue FIFO across growth");
    }

    static void part1Catalog() {
        ShopService s = new ShopService(new SearchEngine(), 1500);
        Catalog c = s.catalog;
        check(c.size() == 1500 && c.treeValid(), "catalogue seeded, AVL valid");

        Catalog.Query q = new Catalog.Query();
        q.minPrice = 1_000_000; q.maxPrice = 2_000_000; q.category = "Shoes"; q.size = 100000; q.sort = "price_asc";
        Catalog.Page pg = c.query(q);
        int exp = 0;
        for (Product p : c.all()) if (p.category.equals("Shoes") && p.effectivePrice() >= 1_000_000 && p.effectivePrice() <= 2_000_000) exp++;
        boolean sorted = true;
        for (int i = 1; i < pg.items.length; i++) if (pg.items[i - 1].effectivePrice() > pg.items[i].effectivePrice()) sorted = false;
        check(pg.total == exp && exp > 0 && sorted, "browse: price range + category + sort equals brute force");

        q = new Catalog.Query(); q.q = "black hoodie"; q.size = 1000;
        pg = c.query(q);
        boolean all = pg.total > 0;
        for (Product p : pg.items) { String t = (p.name + " " + p.description + " " + String.join(" ", p.colors)).toLowerCase(); if (!t.contains("black") || !t.contains("hoodie")) all = false; }
        check(all, "search 'black hoodie' returns only products matching both words");

        Product p0 = c.all()[0];
        long before = p0.effectivePrice();
        c.setSalePrice(p0.sku, before / 2 / 10000 * 10000);
        q = new Catalog.Query(); q.minPrice = 0; q.maxPrice = before / 2 / 10000 * 10000; q.size = 100000;
        boolean found = false; for (Product p : c.query(q).items) if (p == p0) found = true;
        check(found && c.treeValid(), "sale price change re-keys the AVL tree");

        q = new Catalog.Query(); q.sort = "rating"; q.size = 50;
        Product[] top = c.query(q).items; boolean rs = true;
        for (int i = 1; i < top.length; i++) if (top[i - 1].rating < top[i].rating) rs = false;
        check(rs, "sort by rating descending");
        Product[] rel = c.related(p0.sku, 4);
        boolean relOk = rel.length > 0; for (Product x : rel) if (!x.category.equals(p0.category) || x == p0) relOk = false;
        check(relOk, "related products share category");
    }

    // ---------- PART 2: stores ----------
    static void part2Stores() {
        ShopService s = new ShopService(new SearchEngine(), 300);
        ShopService.StoreDist[] d = s.nearest(10.7769, 106.7009, "", 3);      // Ho Chi Minh City centre
        check(d.length == 3 && d[0].store.id.equals("HCM01") && d[0].km < d[1].km + 1e-9 && d[1].km <= d[2].km, "nearest stores sorted by distance");
        ShopService.StoreDist[] h = s.nearest(10.7769, 106.7009, "ha noi", 10);
        boolean allHanoi = h.length > 0; for (ShopService.StoreDist x : h) if (!x.store.city.equals("Ha Noi")) allHanoi = false;
        check(allHanoi, "store text search via the full-text engine");
        check(Math.abs(Store.km(21.0285, 105.8542, 10.8231, 106.6297) - 1138) < 25, "haversine Hanoi–HCMC about 1,140 km");
        Product p = s.catalog.all()[5];
        int[] st = s.stockBySize(p.sku, p.sizes[0]);
        check(st.length == s.stores().length + 1 && st[0] >= 5, "stock by size lists online + every store");
    }

    // ---------- PART 3: cart ----------
    static void part3Cart() {
        ShopService s = new ShopService(new SearchEngine(), 300);
        Product p = s.catalog.all()[10], q = s.catalog.all()[11];
        String u = "u1";
        check(s.cartAdd(u, p.sku, p.sizes[0], 2) == null, "add to cart");
        check(s.cartAdd(u, p.sku, p.sizes[0], 1) == null && s.session(u).cart.qty(p.sku, p.sizes[0]) == 3, "same sku+size merges");
        check(s.cartAdd(u, q.sku, q.sizes[1], 1) == null && s.session(u).cart.lineCount() == 2, "second line appended");
        check(s.cartAdd(u, p.sku, "99", 1) != null, "invalid size rejected");
        check(s.cartAdd(u, p.sku, p.sizes[0], 20) != null, "over max-per-line rejected");
        s.cartSet(u, p.sku, p.sizes[0], 0);
        check(s.session(u).cart.lineCount() == 1, "remove line");
        check(s.cartUndo(u) && s.session(u).cart.qty(p.sku, p.sizes[0]) == 3, "undo remove restores quantity");
        check(s.cartUndo(u) && s.cartUndo(u) && s.cartUndo(u) && !s.cartUndo(u) && s.session(u).cart.lineCount() == 0, "undo all the way back, then nothing to undo");

        s.inventory.set(Store.ONLINE, p.sku, p.sizes[1], 2);
        check(s.cartAdd(u, p.sku, p.sizes[1], 3) != null, "cannot add more than online stock");

        long price = p.effectivePrice();
        s.cartAdd(u, p.sku, p.sizes[0], 1);
        ShopService.Quote z = s.quote(u, false);
        check(z.subtotal == price && z.shipping == (price >= Promo.FREE_SHIP_THRESHOLD ? 0 : Promo.SHIP_FEE), "quote: subtotal + shipping rule");
        check(s.setPromo(u, "puma10") == null && s.quote(u, false).discount == price / 10, "PUMA10 = 10% off");
        check(s.setPromo(u, "NOPE") != null, "unknown promo rejected");
        check(s.quote(u, true).shipping == 0, "click & collect has no shipping fee");
    }

    // ---------- PART 4: orders ----------
    static void part4Orders() {
        ShopService s = new ShopService(new SearchEngine(), 300);
        Product p = s.catalog.all()[20]; String sz = p.sizes[0], u = "buyer";
        s.inventory.set(Store.ONLINE, p.sku, sz, 5);
        s.cartAdd(u, p.sku, sz, 2);
        Object r = s.checkout(u, "An Nguyen", "0900000000", "1 Le Loi, D1", "WEB");
        check(r instanceof Order && s.inventory.get(Store.ONLINE, p.sku, sz) == 3, "checkout reserves stock");
        Order o1 = (Order) r;
        check(s.session(u).cart.lineCount() == 0 && s.pendingCount() == 1, "cart emptied, order queued");

        s.cartAdd(u, p.sku, sz, 1);
        Order o2 = (Order) s.checkout(u, "An Nguyen", "0900000000", "1 Le Loi, D1", "WEB");
        check(s.cancel(u, o1.id) == null && s.inventory.get(Store.ONLINE, p.sku, sz) == 4, "cancel releases reserved stock");
        Order done = s.processNext();
        check(done == o2 && o2.status.equals(Order.CONFIRMED), "queue skips cancelled order, confirms next (FIFO)");
        check(s.processNext() == null, "queue empty");
        check(s.cancel(u, o2.id) != null, "confirmed order cannot be cancelled");

        s.inventory.set("HCM01", p.sku, sz, 1);
        s.cartAdd(u, p.sku, sz, 2);
        check(s.checkout(u, "An", "0900000000", "", "HCM01") instanceof String, "pickup fails when the store lacks stock");
        s.inventory.set("HCM01", p.sku, sz, 5);
        check(s.checkout(u, "An", "0900000000", "", "HCM01") instanceof Order && s.inventory.get("HCM01", p.sku, sz) == 3, "pickup reserves stock at that store");
        check(s.ordersOf(u).length == 3 && s.ordersOf("other").length == 0, "order history is per user");
        check(s.checkout(u, "", "1", "", "WEB") instanceof String, "empty bag / missing details rejected");
    }

    // ---------- PART 5: "Mới về" (cờ isNew) + sản phẩm mẫu + thứ tự releaseRank ----------
    static void part5NewArrivals() {
        Product[] all = SampleProducts.generate(1000, 7);
        ShopService s = new ShopService(new SearchEngine(), all);
        Catalog c = s.catalog;
        int expNew = 0;
        for (Product p : all) if (p.isNew) expNew++;
        check(c.size() == 1000 && expNew > 80 && expNew < 250, "sample catalogue: 1000 products, about 15% flagged isNew");

        Catalog.Query q = new Catalog.Query(); q.newOnly = true; q.sort = "newest"; q.size = 100000;
        Catalog.Page pg = c.query(q);
        boolean onlyNew = true, ordered = true;
        for (int i = 0; i < pg.items.length; i++) {
            if (!pg.items[i].isNew) onlyNew = false;
            if (i > 0 && pg.items[i - 1].releaseRank < pg.items[i].releaseRank) ordered = false;
        }
        check(pg.total == expNew && onlyNew, "newOnly returns exactly the isNew products (browse)");
        check(ordered, "newOnly + sort=newest is ordered by releaseRank, newest first");

        q = new Catalog.Query(); q.newOnly = true; q.q = "hoodie"; q.size = 1000;
        pg = c.query(q);
        boolean ok = true;
        for (Product p : pg.items) if (!p.isNew || !p.name.toLowerCase().contains("hoodie")) ok = false;
        check(pg.total > 0 && ok, "newOnly also works together with the search box");

        q = new Catalog.Query(); q.newOnly = true; q.category = "Shoes"; q.minPrice = 2_000_000; q.size = 100000;
        pg = c.query(q);
        int exp = 0;
        for (Product p : all) if (p.isNew && p.category.equals("Shoes") && p.effectivePrice() >= 2_000_000) exp++;
        check(pg.total == exp && exp > 0, "newOnly + category + price range equals brute force");

        q = new Catalog.Query(); q.newOnly = true; q.onSaleOnly = true; q.size = 100000;
        check(c.query(q).total == 0, "sample new arrivals are never on sale");

        // bộ sinh mẫu: lặp lại được, SKU/tên duy nhất, dữ liệu hợp lệ
        Product[] again = SampleProducts.generate(1000, 7);
        boolean same = again.length == all.length;
        java.util.HashSet<String> skus = new java.util.HashSet<>(), names = new java.util.HashSet<>();
        boolean valid = true;
        for (int i = 0; i < all.length; i++) {
            if (!all[i].sku.equals(again[i].sku) || !all[i].name.equals(again[i].name) || all[i].price != again[i].price) same = false;
            skus.add(all[i].sku); names.add(all[i].name);
            Product p = all[i];
            if (!p.sku.startsWith("SMP") || p.price <= 0 || p.colors.length == 0 || p.sizes.length == 0) valid = false;
            if (p.salePrice != 0 && p.salePrice >= p.price) valid = false;
            if (p.isNew && (p.salePrice != 0 || p.reviews != 0)) valid = false;
        }
        check(same, "SampleProducts.generate is deterministic for the same seed");
        check(skus.size() == 1000 && names.size() == 1000 && valid, "sample SKUs and names are unique, prices and sizes valid");

        // gộp: sản phẩm thật nằm trên cùng, chạy lại thì thay bộ mẫu cũ
        Product[] real = {
            new Product("A_1", "Giày A", "Shoes", "Unisex", "Running", "", new String[0], new String[]{"40"}, 2_000_000, 0, 0, 0, 5, true),
            new Product("B_1", "Áo B", "Clothing", "Men", "Lifestyle", "", new String[0], new String[]{"M"}, 900_000, 0, 0, 0, 9, false)};
        Product[] m1 = SampleProducts.merge(real, SampleProducts.generate(30, 1));
        Product[] m2 = SampleProducts.merge(m1, SampleProducts.generate(50, 2));
        boolean realOnTop = m2[0].sku.equals("B_1") && m2[1].sku.equals("A_1");
        boolean strictlyDown = true;
        for (int i = 1; i < m2.length; i++) if (m2[i - 1].releaseRank <= m2[i].releaseRank) strictlyDown = false;
        check(m2.length == 52 && realOnTop && strictlyDown, "merge keeps real products on top and replaces the old sample set");
        check(SampleProducts.merge(m2, new Product[0]).length == 2, "merge with 0 samples leaves only the real products");

        // đọc/ghi file + quy tắc releaseRank khi thêm dòng bằng tay
        try {
            java.nio.file.Path f = java.nio.file.Files.createTempFile("puma", ".jsonl");
            ProductDataStore.save(f, m2);
            Product[] back = ProductDataStore.load(f);
            boolean rt = back.length == m2.length;
            for (int i = 0; rt && i < back.length; i++) rt = back[i].sku.equals(m2[i].sku) && back[i].isNew == m2[i].isNew
                    && back[i].releaseRank == m2[i].releaseRank && back[i].price == m2[i].price;
            check(rt, "ProductDataStore save/load round trip keeps isNew and releaseRank");

            String extra = "{\"sku\":\"HAND_1\",\"name\":\"Giày thêm tay\",\"category\":\"Shoes\",\"price\":1000000,\"isNew\":true}\n";
            java.nio.file.Files.writeString(f, java.nio.file.Files.readString(f) + extra);
            Product[] withHand = ProductDataStore.load(f);
            Product hand = withHand[withHand.length - 1];
            int maxOthers = 0;
            for (int i = 0; i < withHand.length - 1; i++) maxOthers = Math.max(maxOthers, withHand[i].releaseRank);
            check(hand.sku.equals("HAND_1") && hand.releaseRank > maxOthers && hand.isNew,
                    "a hand-added line without releaseRank becomes the newest product");

            java.nio.file.Files.writeString(f, "{\"sku\":\"X1\",\"name\":\"x1\",\"category\":\"Shoes\",\"price\":1}\n"
                    + "{\"sku\":\"X2\",\"name\":\"x2\",\"category\":\"Shoes\",\"price\":1}\n");
            Product[] legacy = ProductDataStore.load(f);
            check(legacy[0].releaseRank > legacy[1].releaseRank, "file without any releaseRank: first line is still the newest");
            java.nio.file.Files.deleteIfExists(f);
        } catch (java.io.IOException e) {
            check(false, "file round trip: " + e.getMessage());
        }
    }
}
