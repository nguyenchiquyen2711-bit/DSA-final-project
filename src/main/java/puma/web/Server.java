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

public final class Server {

    interface Handler {
        String handle(HttpExchange ex, Map<String, String> q) throws Exception;
    }

    private final SearchEngine engine;
    private final File webDir;
    private final puma.shop.ShopService shop;

    public Server(SearchEngine engine, File webDir) {
        this(engine, webDir, null);
    }

    public Server(SearchEngine engine, File webDir, puma.shop.ShopService shop) {
        this.engine = engine;
        this.webDir = webDir;
        this.shop = shop;
    }

    public void start(int port) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress(port), 0);

        s.createContext("/", this::page);

        api(s, "/api/search", (ex, q) -> search(q));
        api(s, "/api/compare", (ex, q) -> compare(q));
        api(s, "/api/stats", (ex, q) -> stats());
        api(s, "/api/doc", this::doc);
        api(s, "/api/import", this::importData);

        if (shop != null) ShopApi.register(this, s, shop);

        s.setExecutor(Executors.newFixedThreadPool(4));
        s.start();

        System.out.println("A01 search GUI: http://localhost:" + port + "/");
    }

    // ---------- endpoints ----------

    private String search(Map<String, String> q) {
        int k = clamp(num(q.get("k"), 10), 1, 100);
        SearchResult r = engine.search(q.getOrDefault("q", ""), k);

        StringBuilder b = new StringBuilder("{");
        b.append("\"tookMs\":").append(ms(r.nanos))
         .append(",\"totalMatches\":").append(r.totalMatches)
         .append(",\"postingVisits\":").append(r.postingVisits)
         .append(",\"expandedTerms\":").append(r.expandedTerms)
         .append(",\"hits\":[");

        for (int i = 0; i < r.hits.length; i++) {
            SearchResult.Hit h = r.hits[i];

            if (i > 0) b.append(',');

            b.append("{\"id\":").append(str(h.id))
             .append(",\"score\":").append(h.score)
             .append(",\"fields\":[");

            boolean first = true;

            for (int f = 0; f < 3; f++) {
                if ((h.fieldMask & (1 << f)) != 0) {
                    if (!first) b.append(',');
                    b.append(str(Fields.NAME[f]));
                    first = false;
                }
            }

            b.append("],\"titleHtml\":").append(str(h.titleHtml))
             .append(",\"snippetField\":").append(h.snippetField)
             .append(",\"snippetHtml\":").append(str(h.snippetHtml))
             .append('}');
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

            List<BruteForceSearcher.Match> o =
                    BruteForceSearcher.search(engine.store(), text, k);

            long t2 = System.nanoTime();

            String diff = BruteForceSearcher.diff(r, o);

            return "{\"same\":" + (diff == null)
                    + ",\"diff\":" + (diff == null ? "null" : str(diff))
                    + ",\"indexMs\":" + ms(t1 - t0)
                    + ",\"oracleMs\":" + ms(t2 - t1)
                    + ",\"speedup\":"
                    + String.format(
                            Locale.ROOT,
                            "%.1f",
                            (double) (t2 - t1) / Math.max(1, t1 - t0)
                    )
                    + "}";
        }
    }

    private String stats() {
        long[] s = engine.stats();

        return "{\"docs\":" + s[0]
                + ",\"terms\":" + s[1]
                + ",\"trieNodes\":" + s[2]
                + ",\"postings\":" + s[3]
                + ",\"indexBytes\":" + s[4]
                + ",\"textChars\":" + s[5]
                + "}";
    }

    private String doc(HttpExchange ex, Map<String, String> q)
            throws IOException {

        String m = ex.getRequestMethod();

        if (m.equals("GET")) {
            Document d = engine.get(q.getOrDefault("id", ""));

            if (d == null) return fail("not found");

            return "{\"ok\":true,\"id\":" + str(d.id)
                    + ",\"title\":" + str(d.title)
                    + ",\"description\":" + str(d.description)
                    + ",\"content\":" + str(d.content) + "}";
        }

        if (m.equals("DELETE")) {
            return engine.delete(q.getOrDefault("id", ""))
                    ? ok("deleted")
                    : fail("id not found");
        }

        Map<String, String> j = JsonLite.parseObject(body(ex));

        if (j == null) return fail("invalid JSON");

        Document d = new Document(
                j.get("id"),
                j.get("title"),
                j.get("description"),
                j.get("content")
        );

        if (m.equals("POST")) {
            return engine.add(d)
                    ? ok("added")
                    : fail("id empty or already exists");
        }

        if (m.equals("PUT")) {
            return engine.update(d)
                    ? ok("updated")
                    : fail("id not found");
        }

        return fail("method not allowed");
    }

    private String importData(HttpExchange ex, Map<String, String> q)
            throws IOException {

        long t0 = System.nanoTime();

        DataLoader.Report r = DataLoader.load(
                new StringReader(body(ex)),
                q.getOrDefault("format", "jsonl"),
                engine
        );

        return "{\"ok\":true,\"added\":" + r.added
                + ",\"skipped\":" + r.skipped
                + ",\"ms\":" + ms(System.nanoTime() - t0)
                + "}";
    }

    // ---------- page ----------

    private void page(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();

        String file = path.equals("/") && shop != null
                ? "shop.html"
                : path.equals("/lab") || path.equals("/")
                ? "index.html"
                : null;

        File f = file == null ? null : new File(webDir, file);

        if (f == null || !f.exists()) {
            send(ex, 404, "text/plain", "not found");
            return;
        }

        send(
                ex,
                200,
                "text/html; charset=utf-8",
                new String(
                        Files.readAllBytes(f.toPath()),
                        StandardCharsets.UTF_8
                )
        );
    }

    // ---------- helpers ----------

    void api(HttpServer s, String path, Handler h) {
        s.createContext(path, ex -> {
            try {
                send(
                        ex,
                        200,
                        "application/json; charset=utf-8",
                        h.handle(ex, query(ex))
                );
            } catch (Exception e) {
                send(
                        ex,
                        500,
                        "application/json; charset=utf-8",
                        fail(String.valueOf(e))
                );
            }
        });
    }

    static Map<String, String> query(HttpExchange ex) throws IOException {
        Map<String, String> m = new HashMap<>();

        String raw = ex.getRequestURI().getRawQuery();

        if (raw == null) return m;

        for (String kv : raw.split("&")) {
            int i = kv.indexOf('=');

            if (i > 0) {
                m.put(
                        URLDecoder.decode(kv.substring(0, i), "UTF-8"),
                        URLDecoder.decode(kv.substring(i + 1), "UTF-8")
                );
            }
        }

        return m;
    }

    static String body(HttpExchange ex) throws IOException {
        return new String(
                ex.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );
    }

    static void send(
            HttpExchange ex,
            int code,
            String type,
            String text
    ) throws IOException {

        byte[] b = text.getBytes(StandardCharsets.UTF_8);

        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, b.length);

        try (OutputStream o = ex.getResponseBody()) {
            o.write(b);
        }
    }

    static String ok(String m) {
        return "{\"ok\":true,\"message\":" + str(m) + "}";
    }

    static String fail(String m) {
        return "{\"ok\":false,\"message\":" + str(m) + "}";
    }

    static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.3f", nanos / 1e6);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static int num(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    static String str(String s) {
        StringBuilder b = new StringBuilder("\"");

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            switch (c) {
                case '"':
                    b.append("\\\"");
                    break;
                case '\\':
                    b.append("\\\\");
                    break;
                case '\n':
                    b.append("\\n");
                    break;
                case '\r':
                    b.append("\\r");
                    break;
                case '\t':
                    b.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
            }
        }

        return b.append('"').toString();
    }
}
