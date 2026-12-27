package puma.web;

import com.sun.net.httpserver.HttpServer;
import java.lang.management.ManagementFactory;
import java.util.*;
import puma.Bench;
import puma.search.*;
import puma.shop.*;
import static puma.web.Server.*;

/** DSA Lab dashboard endpoints (/api/lab/...). Read-only: nothing here changes the index or the shop. */
final class LabApi {
    private LabApi() {}

    private static final String[][] SEARCH_SET = {
        {"gi", "tiền tố ngắn: Trie mở rộng nhiều từ"}, {"giày ", "một từ trọn vẹn: duyệt một danh sách posting"},
        {"giày nam ", "hai từ: duyệt danh sách ngắn, dò nhị phân danh sách kia"}, {"giày chạy bộ ni", "từ trọn vẹn + tiền tố"},
        {"puma ", "từ rất phổ biến: danh sách posting dài"}, {"ferrari ", "từ hiếm: danh sách ngắn"}, {"zzzz ", "không khớp: thoát sớm"}, {"giay ", "gõ không dấu: cùng kết quả với “giày”"}};
    private static final String[] PREFIXES = {"g", "ni", "pu", "fer"};

    static void register(Server srv, HttpServer s, SearchEngine engine, ShopService shop) {
        srv.api(s, "/api/lab/overview", (ex, q) -> overview(engine, shop));
        srv.api(s, "/api/lab/bench", (ex, q) -> bench(engine, shop, clamp(num(q.get("runs"), 20), 1, 100)));
        srv.api(s, "/api/lab/explain", (ex, q) -> explain(engine, q.getOrDefault("q", "")));
        srv.api(s, "/api/lab/scale", (ex, q) -> scale(clamp(num(q.get("docs"), 10000), 1000, 300000)));
    }

    private static boolean scaling;

    /** Builds a separate engine over `docs` synthetic documents (the live shop index is untouched). One run at a time. */
    private static String scale(int docs) {
        synchronized (LabApi.class) {
            if (scaling) return fail("Đang có một lần đo quy mô khác, hãy đợi nó xong.");
            scaling = true;
        }
        try { return Bench.run(docs).toJson(); }
        catch (OutOfMemoryError oom) { return fail("Không đủ bộ nhớ cho " + docs + " tài liệu. Chọn số nhỏ hơn hoặc chạy server với -Xmx lớn hơn."); }
        finally { synchronized (LabApi.class) { scaling = false; } }
    }

    private static String f(double v) { return String.format(Locale.ROOT, "%.4f", v); }

    /** Warms the JIT, then times `runs` calls; returns {average ms, p95 ms}. */
    private static double[] time(int runs, Runnable r) {
        for (int i = 0; i < 5; i++) r.run();
        long[] t = new long[runs];
        long sum = 0;
        for (int i = 0; i < runs; i++) { long a = System.nanoTime(); r.run(); t[i] = System.nanoTime() - a; sum += t[i]; }
        Arrays.sort(t);
        return new double[]{sum / 1e6 / runs, t[Math.min(runs - 1, (int) Math.ceil(runs * 0.95) - 1)] / 1e6};
    }

    private static String counts(Map<String, Integer> m) {
        StringBuilder b = new StringBuilder("{");
        for (Map.Entry<String, Integer> x : m.entrySet()) { if (b.length() > 1) b.append(','); b.append(str(x.getKey())).append(':').append(x.getValue()); }
        return b.append('}').toString();
    }

    private static String overview(SearchEngine e, ShopService shop) {
        long[] s = e.stats();
        Runtime rt = Runtime.getRuntime();
        StringBuilder b = new StringBuilder("{\"engine\":{\"docs\":").append(s[0]).append(",\"terms\":").append(s[1]).append(",\"trieNodes\":").append(s[2])
            .append(",\"postings\":").append(s[3]).append(",\"indexBytes\":").append(s[4]).append(",\"textChars\":").append(s[5]).append('}')
            .append(",\"jvm\":{\"usedMb\":").append((rt.totalMemory() - rt.freeMemory()) >> 20).append(",\"maxMb\":").append(rt.maxMemory() >> 20)
            .append(",\"uptimeSec\":").append(ManagementFactory.getRuntimeMXBean().getUptime() / 1000).append('}');
        if (shop != null) {
            Catalog c = shop.catalog;
            Product[] all = c.all();
            int photo = 0, sale = 0;
            Map<String, Integer> cat = new TreeMap<>(), sport = new TreeMap<>(), gender = new TreeMap<>();
            for (Product p : all) {
                if (p.image != null && p.image.startsWith("http")) photo++;
                if (p.discountPercent() > 0) sale++;
                cat.merge(p.category, 1, Integer::sum); sport.merge(p.sport, 1, Integer::sum); gender.merge(p.gender, 1, Integer::sum);
            }
            int n = Math.max(1, c.size());
            b.append(",\"shop\":{\"products\":").append(all.length).append(",\"photos\":").append(photo).append(",\"onSale\":").append(sale)
             .append(",\"avl\":{\"height\":").append(c.height()).append(",\"min\":").append(32 - Integer.numberOfLeadingZeros(n))
             .append(",\"max\":").append((int) Math.floor(1.4405 * Math.log(n + 2) / Math.log(2) - 0.3277)).append(",\"valid\":").append(c.treeValid()).append('}')
             .append(",\"pendingOrders\":").append(shop.pendingCount()).append(",\"orders\":").append(shop.allOrders().length)
             .append(",\"category\":").append(counts(cat)).append(",\"sport\":").append(counts(sport)).append(",\"gender\":").append(counts(gender)).append('}');
        }
        return b.append('}').toString();
    }

    private static Catalog.Query cq(String text, String cat, String sport, long min, long max, String sort) {
        Catalog.Query c = new Catalog.Query();
        c.q = text; c.category = cat; c.sport = sport; c.sort = sort; c.minPrice = min;
        if (max > 0) c.maxPrice = max;
        return c;
    }

    private static String bench(SearchEngine e, ShopService shop, int runs) {
        StringBuilder b = new StringBuilder("{\"runs\":").append(runs).append(",\"search\":[");
        for (int i = 0; i < SEARCH_SET.length; i++) {
            String text = SEARCH_SET[i][0];
            SearchResult r = e.search(text, 10);
            boolean same;
            synchronized (e) { same = BruteForceSearcher.diff(r, BruteForceSearcher.search(e.store(), text, 10)) == null; }
            double[] idx = time(runs, () -> e.search(text, 10));
            double[] scan = time(Math.min(runs, 20), () -> { synchronized (e) { BruteForceSearcher.search(e.store(), text, 10); } });
            if (i > 0) b.append(',');
            b.append("{\"q\":").append(str(text)).append(",\"note\":").append(str(SEARCH_SET[i][1])).append(",\"matches\":").append(r.totalMatches)
             .append(",\"visits\":").append(r.postingVisits).append(",\"expanded\":").append(r.expandedTerms).append(",\"indexAvg\":").append(f(idx[0]))
             .append(",\"indexP95\":").append(f(idx[1])).append(",\"scanAvg\":").append(f(scan[0])).append(",\"same\":").append(same).append('}');
        }
        b.append("],\"suggest\":[");
        for (int i = 0; i < PREFIXES.length; i++) {
            String p = PREFIXES[i];
            double[] t = time(runs, () -> e.suggest(p, 6));
            if (i > 0) b.append(',');
            b.append("{\"q\":").append(str(p)).append(",\"terms\":").append(e.suggest(p, 6).length).append(",\"avg\":").append(f(t[0])).append(",\"p95\":").append(f(t[1])).append('}');
        }
        b.append("],\"shop\":[");
        if (shop != null) {
            Object[][] sc = {{"Duyệt tất cả, xếp mới nhất", cq("", "", "", 0, 0, "newest")}, {"Lọc giá 1–3 triệu (cây AVL)", cq("", "", "", 1000000, 3000000, "price_asc")},
                {"Giày chạy bộ, giá giảm dần", cq("", "Shoes", "Running", 0, 0, "price_desc")}, {"Tìm “giày nam”, giá tăng dần", cq("giày nam ", "", "", 0, 0, "price_asc")},
                {"Tìm “ferrari”", cq("ferrari ", "", "", 0, 0, "relevance")}};
            for (int i = 0; i < sc.length; i++) {
                Catalog.Query c = (Catalog.Query) sc[i][1];
                double[] t = time(runs, () -> shop.catalog.query(c));
                if (i > 0) b.append(',');
                b.append("{\"q\":").append(str((String) sc[i][0])).append(",\"total\":").append(shop.catalog.query(c).total).append(",\"avg\":").append(f(t[0])).append(",\"p95\":").append(f(t[1])).append('}');
            }
        }
        return b.append("]}").toString();
    }

    /** Shows how one query is processed: words, document frequencies, prefix expansion, work done. */
    private static String explain(SearchEngine e, String text) {
        ParsedQuery pq = QueryParser.parse(text);
        StringBuilder b = new StringBuilder("{\"completed\":[");
        String shortest = null;
        int best = Integer.MAX_VALUE;
        for (int i = 0; i < pq.completed.length; i++) {
            int df = e.df(pq.completed[i]);
            if (df < best) { best = df; shortest = pq.completed[i]; }
            if (i > 0) b.append(',');
            b.append("{\"word\":").append(str(pq.completed[i])).append(",\"df\":").append(df).append('}');
        }
        b.append("],\"prefix\":");
        if (pq.prefix == null) b.append("null");
        else {
            String[] top = e.suggest(pq.prefix, 8);
            b.append("{\"text\":").append(str(pq.prefix)).append(",\"top\":[");
            for (int i = 0; i < top.length; i++) { if (i > 0) b.append(','); b.append("{\"word\":").append(str(top[i])).append(",\"df\":").append(e.df(top[i])).append('}'); }
            b.append("]}");
        }
        SearchResult r = e.search(text, 10);
        return b.append(",\"shortest\":").append(shortest == null ? "null" : str(shortest)).append(",\"matches\":").append(r.totalMatches)
            .append(",\"visits\":").append(r.postingVisits).append(",\"expanded\":").append(r.expandedTerms).append(",\"ms\":").append(ms(r.nanos)).append('}').toString();
    }
}
