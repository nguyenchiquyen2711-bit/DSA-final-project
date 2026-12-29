package puma.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.Executors;
import puma.data.DataLoader;
import puma.data.JsonLite;
import puma.model.Document;
import puma.model.Fields;
import puma.search.*;

/** Tiny HTTP layer (JDK built-in server, no dependencies). The GUI lives in web/index.html. */
public final class Server {
    interface Handler { String handle(HttpExchange ex, Map<String, String> q) throws Exception; }

    private final SearchEngine engine;
    private final File webDir;
    private final puma.shop.ShopService shop;
    private puma.shop.Accounts accounts;
    private puma.shop.Reviews reviews;

    public Server(SearchEngine engine, File webDir) { this(engine, webDir, null); }
    public Server(SearchEngine engine, File webDir, puma.shop.ShopService shop) { this.engine = engine; this.webDir = webDir; this.shop = shop; }

    public void start(int port) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress(port), 0);
        s.createContext("/", this::page);
        api(s, "/api/search", (ex, q) -> search(q));
        api(s, "/api/compare", (ex, q) -> compare(q));
        api(s, "/api/stats", (ex, q) -> stats());
        api(s, "/api/doc", this::doc);
        api(s, "/api/import", this::importData);
        if (shop != null) ShopApi.register(this, s, shop);
        LabApi.register(this, s, engine, shop);
        s.setExecutor(Executors.newFixedThreadPool(4));
        s.start();
        System.out.println("PUMA shop: http://localhost:" + port + "/   |   DSA lab (search internals): http://localhost:" + port + "/lab");
    }

    // ---------- endpoints ----------
    private String dym(SearchResult r, String text) {
        String s = r.totalMatches == 0 ? engine.didYouMean(text) : null;
        return s == null ? "null" : str(s);
    }

    private String search(Map<String, String> q) {
        int k = clamp(num(q.get("k"), 10), 1, 100);
        SearchResult r = engine.search(q.getOrDefault("q", ""), k);
        StringBuilder b = new StringBuilder("{");
        b.append("\"tookMs\":").append(ms(r.nanos)).append(",\"totalMatches\":").append(r.totalMatches)
         .append(",\"postingVisits\":").append(r.postingVisits).append(",\"expandedTerms\":").append(r.expandedTerms)
         .append(",\"didYouMean\":").append(dym(r, q.getOrDefault("q", "")))
         .append(",\"hits\":[");
        for (int i = 0; i < r.hits.length; i++) {
            SearchResult.Hit h = r.hits[i];
            if (i > 0) b.append(',');
            b.append("{\"id\":").append(str(h.id)).append(",\"score\":").append(h.score).append(",\"fields\":[");
            boolean first = true;
            for (int f = 0; f < 3; f++) if ((h.fieldMask & (1 << f)) != 0) { if (!first) b.append(','); b.append(str(Fields.NAME[f])); first = false; }
            b.append("],\"titleHtml\":").append(str(h.titleHtml)).append(",\"snippetField\":").append(h.snippetField)
             .append(",\"snippetHtml\":").append(str(h.snippetHtml)).append('}');
        }
        return b.append("]}").toString();
    }

    private String compare(Map<String, String> q) {
        int k = clamp(num(q.get("k"), 10), 1, 100);
        String text = q.getOrDefault("q", "");
        synchronized (engine) {
            long t0 = System.nanoTime();
            SearchResult r = engine.search(text, k);
            long t1 = System.nanoTime();
            List<BruteForceSearcher.Match> o = BruteForceSearcher.search(engine.store(), text, k);
            long t2 = System.nanoTime();
            String diff = BruteForceSearcher.diff(r, o);
            return "{\"same\":" + (diff == null) + ",\"diff\":" + (diff == null ? "null" : str(diff))
                    + ",\"indexMs\":" + ms(t1 - t0) + ",\"oracleMs\":" + ms(t2 - t1)
                    + ",\"speedup\":" + String.format(Locale.ROOT, "%.1f", (double) (t2 - t1) / Math.max(1, t1 - t0)) + "}";
        }
    }

    private String stats() {
        long[] s = engine.stats();
        return "{\"docs\":" + s[0] + ",\"terms\":" + s[1] + ",\"trieNodes\":" + s[2] + ",\"postings\":" + s[3]
                + ",\"indexBytes\":" + s[4] + ",\"textChars\":" + s[5] + "}";
    }

    private String doc(HttpExchange ex, Map<String, String> q) throws IOException {
        String m = ex.getRequestMethod();
        if (!m.equals("GET") && !isAdmin(q)) return fail(ADMIN_ONLY);
        if (m.equals("GET")) {
            Document d = engine.get(q.getOrDefault("id", ""));
            if (d == null) return fail("not found");
            return "{\"ok\":true,\"id\":" + str(d.id) + ",\"title\":" + str(d.title)
                    + ",\"description\":" + str(d.description) + ",\"content\":" + str(d.content) + "}";
        }
        if (m.equals("DELETE")) return engine.delete(q.getOrDefault("id", "")) ? ok("deleted") : fail("id not found");
        Map<String, String> j = JsonLite.parseObject(body(ex));
        if (j == null) return fail("invalid JSON");
        Document d = new Document(j.get("id"), j.get("title"), j.get("description"), j.get("content"));
        if (m.equals("POST")) return engine.add(d) ? ok("added") : fail("id empty or already exists");
        if (m.equals("PUT")) return engine.update(d) ? ok("updated") : fail("id not found");
        return fail("method not allowed");
    }

    private String importData(HttpExchange ex, Map<String, String> q) throws IOException {
        if (!isAdmin(q)) return fail(ADMIN_ONLY);
        long t0 = System.nanoTime();
        DataLoader.Report r = DataLoader.load(new StringReader(body(ex, 20 * 1024 * 1024)), q.getOrDefault("format", "jsonl"), engine);
        return "{\"ok\":true,\"added\":" + r.added + ",\"skipped\":" + r.skipped + ",\"ms\":" + ms(System.nanoTime() - t0) + "}";
    }

    private void page(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.startsWith("/images/") || path.startsWith("/fonts/")) { serveStatic(ex, path); return; }
        if (path.equals("/robots.txt")) { send(ex, 200, "text/plain", "User-agent: *\nDisallow: /api/\n"); return; }
        String file = path.equals("/") && shop != null ? "shop.html" : path.equals("/lab") || path.equals("/") ? "index.html" : null;
        File f = file == null ? null : new File(webDir, file);
        if (f == null || !f.exists()) { send(ex, 404, "text/html; charset=utf-8", "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><title>Không tìm thấy</title><body style='font-family:sans-serif;text-align:center;padding:15vh 16px'><h1>Không tìm thấy trang</h1><a href=/>Về cửa hàng</a>"); return; }
        send(ex, 200, "text/html; charset=utf-8", new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    }

    File webDir() { return webDir; }

    /** Phục vụ tệp tĩnh (ảnh, phông chữ) trong web/images và web/fonts; chặn truy cập ra ngoài thư mục web. */
    private void serveStatic(HttpExchange ex, String path) throws IOException {
        String folder = path.startsWith("/images/") ? "images" : "fonts";
        File root = new File(webDir, folder).getCanonicalFile();       // chỉ cho phép đọc trong đúng thư mục này
        File f = new File(webDir, path.substring(1)).getCanonicalFile();
        if (!f.getPath().startsWith(root.getPath() + File.separator) || !f.isFile()) {
            send(ex, 404, "text/plain", "not found");
            return;
        }
        byte[] data = Files.readAllBytes(f.toPath());
        ex.getResponseHeaders().set("Content-Type", contentType(f.getName()));
        ex.getResponseHeaders().set("Cache-Control", "public, max-age=3600");
        secure(ex);
        ex.sendResponseHeaders(200, data.length);
        try (java.io.OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    private static String contentType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".avif")) return "image/avif";
        if (n.endsWith(".svg")) return "image/svg+xml";
        if (n.endsWith(".woff2")) return "font/woff2";
        if (n.endsWith(".woff")) return "font/woff";
        return "application/octet-stream";
    }

    // ---------- helpers ----------
    public Server auth(puma.shop.Accounts a, puma.shop.Reviews r) { this.accounts = a; this.reviews = r; return this; }
    puma.shop.Accounts accounts() { return accounts; }
    puma.shop.Reviews reviews() { return reviews; }
    /** Without accounts configured the server keeps its old open behaviour (useful for the lab-only mode). */
    boolean isAdmin(Map<String, String> q) { return accounts == null || "admin".equals(q.get("role")); }
    private static final String ADMIN_ONLY = "Chỉ tài khoản quản trị mới làm được việc này. Hãy đăng nhập bằng tài khoản quản trị ở trang cửa hàng.";

    /** Fills u, role, name, email from the X-Token header. A client can never claim an account id or a role by itself. */
    private void identify(HttpExchange ex, Map<String, String> q) {
        puma.shop.Accounts.User me = accounts == null ? null : accounts.user(ex.getRequestHeaders().getFirst("X-Token"));
        q.remove("role"); q.remove("name"); q.remove("email");
        if (me != null) { q.put("u", me.id); q.put("role", me.role); q.put("name", me.name); q.put("email", me.email); }
        else { if (q.getOrDefault("u", "").startsWith("acc_")) q.put("u", "guest"); q.put("role", "guest"); }
    }

    void api(HttpServer s, String path, Handler h) {
        s.createContext(path, ex -> {
            try {
                Map<String, String> q = query(ex);
                identify(ex, q);
                send(ex, 200, "application/json; charset=utf-8", h.handle(ex, q));
            }
            catch (Exception e) { send(ex, 500, "application/json; charset=utf-8", fail(String.valueOf(e))); }
        });
    }

    static Map<String, String> query(HttpExchange ex) throws IOException {
        Map<String, String> m = new HashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if (raw == null) return m;
        for (String kv : raw.split("&")) {
            int i = kv.indexOf('=');
            if (i > 0) m.put(URLDecoder.decode(kv.substring(0, i), "UTF-8"), URLDecoder.decode(kv.substring(i + 1), "UTF-8"));
        }
        return m;
    }

    static String body(HttpExchange ex) throws IOException { return body(ex, 64 * 1024); }

    static String body(HttpExchange ex, int max) throws IOException {
        byte[] b = ex.getRequestBody().readNBytes(max + 1);
        if (b.length > max) throw new IOException("Dữ liệu gửi lên quá lớn");
        return new String(b, StandardCharsets.UTF_8);
    }

    static void secure(HttpExchange ex) {
        com.sun.net.httpserver.Headers h = ex.getResponseHeaders();
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        h.set("Referrer-Policy", "no-referrer");
        h.set("Content-Security-Policy", "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' data: https://fonts.gstatic.com; img-src 'self' data: https:; frame-ancestors 'none'");
    }

    private static final Map<String, long[]> SIGNUPS = new HashMap<>();

    /** Tối đa 5 lần đăng ký mỗi 10 phút cho một địa chỉ IP. */
    static synchronized boolean allowSignup(HttpExchange ex) {
        long now = System.currentTimeMillis();
        SIGNUPS.values().removeIf(v -> now - v[0] > 600_000);
        return ++SIGNUPS.computeIfAbsent(ex.getRemoteAddress().getAddress().getHostAddress(), k -> new long[]{now, 0})[1] <= 5;
    }

    static void send(HttpExchange ex, int code, String type, String text) throws IOException {
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        secure(ex);
        String accept = ex.getRequestHeaders().getFirst("Accept-Encoding");
        if (b.length > 1024 && accept != null && accept.contains("gzip")) {
            java.io.ByteArrayOutputStream z = new java.io.ByteArrayOutputStream();
            try (java.util.zip.GZIPOutputStream g = new java.util.zip.GZIPOutputStream(z)) { g.write(b); }
            b = z.toByteArray();
            ex.getResponseHeaders().set("Content-Encoding", "gzip");
        }
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(b); }
    }

    static String ok(String m) { return "{\"ok\":true,\"message\":" + str(m) + "}"; }
    static String fail(String m) { return "{\"ok\":false,\"message\":" + str(m) + "}"; }
    static String ms(long nanos) { return String.format(Locale.ROOT, "%.3f", nanos / 1e6); }
    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    static int num(String s, int def) { try { return Integer.parseInt(s); } catch (Exception e) { return def; } }

    static String str(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default: if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
            }
        }
        return b.append('"').toString();
    }
}
