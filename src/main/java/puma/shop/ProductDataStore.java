package puma.shop;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads and writes the shop catalogue as JSONL (one complete product object per line).
 * No third-party JSON library is required.
 */
public final class ProductDataStore {
    private ProductDataStore() {}

    /**
     * Loads a catalogue file. Accepted layouts:
     *  - JSONL: one product object per line;
     *  - one JSON document {"items":[...]} (for example saved from /api/shop/products) or a plain JSON array.
     * Missing values are filled in: gender -> Unisex, sizes -> a default size run for the category,
     * releaseRank -> file order (first product = newest). Duplicate or missing SKUs are rejected.
     */
    public static Product[] load(Path path) throws IOException {
        String text = Files.readString(path, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) text = text.substring(1);       // BOM written by some editors
        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> where = new ArrayList<>();
        if (!readWholeDocument(text, rows, where)) {
            int lineNo = 0;
            for (String line : text.split("\\R", -1)) {
                lineNo++;
                if (line.trim().isEmpty()) continue;
                try {
                    rows.add(asObject(new JsonParser(line).parse()));
                } catch (RuntimeException ex) {
                    throw new IOException("Invalid product JSONL at line " + lineNo + ": " + ex.getMessage(), ex);
                }
                where.add("line " + lineNo);
            }
        }
        // releaseRank: lớn hơn = mới hơn. Nếu không dòng nào ghi releaseRank thì dòng đầu là mới nhất (như bản cũ).
        // Nếu file đã có releaseRank, dòng nào thiếu được coi là MỚI HƠN tất cả (dòng sau mới hơn dòng trước),
        // nên thêm sản phẩm bằng cách chép thêm một dòng vào cuối file là đủ.
        long maxRank = Long.MIN_VALUE;
        for (Map<String, Object> row : rows) {
            Object v = row.get("releaseRank");
            if (v instanceof Number) maxRank = Math.max(maxRank, ((Number) v).longValue());
        }
        boolean anyRank = maxRank != Long.MIN_VALUE;
        int missing = 0;
        List<Product> products = new ArrayList<>();
        Set<String> skus = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            try {
                boolean hasRank = rows.get(i).get("releaseRank") instanceof Number;
                int defaultRank = anyRank ? (int) (maxRank + 1 + (hasRank ? 0 : missing++)) : rows.size() - 1 - i;
                Product product = fromMap(rows.get(i), defaultRank);
                if (product.sku.isEmpty()) throw new IllegalArgumentException("Missing sku");
                if (!skus.add(product.sku)) throw new IllegalArgumentException("Duplicate sku: " + product.sku);
                products.add(product);
            } catch (RuntimeException ex) {
                throw new IOException("Invalid product at " + where.get(i) + ": " + ex.getMessage(), ex);
            }
        }
        return products.toArray(new Product[0]);
    }

    /** Returns true when the text is one JSON document ({"items":[..]} or [..]); rows/where are then filled. */
    private static boolean readWholeDocument(String text, List<Map<String, Object>> rows, List<String> where)
            throws IOException {
        String t = text.trim();
        if (t.isEmpty() || (t.charAt(0) != '[' && t.charAt(0) != '{')) return false;
        boolean wrapped = t.charAt(0) == '[' || t.matches("(?s)^\\{\\s*\"(items|products)\"\\s*:.*");
        Object doc;
        try {
            doc = new JsonParser(t).parse();
        } catch (RuntimeException ex) {
            if (wrapped) throw new IOException("Invalid product JSON file: " + ex.getMessage(), ex);
            return false;                                              // several objects, one per line -> JSONL
        }
        Object list = doc;
        if (doc instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) doc;
            list = m.containsKey("items") ? m.get("items") : m.get("products");
        }
        if (!(list instanceof List)) return false;
        int n = 0;
        for (Object o : (List<?>) list) {
            n++;
            try { rows.add(asObject(o)); }
            catch (RuntimeException ex) { throw new IOException("Invalid product at item " + n + ": " + ex.getMessage(), ex); }
            where.add("item " + n);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object value) {
        if (!(value instanceof Map)) throw new IllegalArgumentException("Expected JSON object");
        return (Map<String, Object>) value;
    }

    /**
     * Loads the fixed catalogue. If the file does not exist, creates it once from
     * the existing deterministic Seed and then loads that saved file.
     */
    public static Product[] loadOrCreate(Path path, int initialCount, long seed) throws IOException {
        if (!Files.exists(path)) {
            Path parent = path.getParent();
            if (parent != null) Files.createDirectories(parent);
            Product[] generated = Seed.products(initialCount, seed);
            save(path, generated);
            System.out.println("Created fixed product catalogue: " + path.toString()
                    + " (" + generated.length + " products)");
        }
        Product[] loaded = load(path);
        if (loaded.length == 0) throw new IOException("Product catalogue is empty: " + path);
        return loaded;
    }

    public static void save(Path path, Product[] products) throws IOException {
        Path parent = path.getParent();
        if (parent != null) Files.createDirectories(parent);
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            for (Product p : products) {
                writer.write(toJson(p));
                writer.newLine();
            }
        }
    }

    private static Product fromMap(Map<String, Object> m, int defaultRank) {
        String sku = string(m, "sku", "");
        String name = string(m, "name", "");
        String category = string(m, "category", "");
        String gender = string(m, "gender", "");
        if (gender.isEmpty()) gender = "Unisex";
        String sport = string(m, "sport", "");
        String description = string(m, "description", "");
        String[] colors = strings(m.get("colors"));
        String[] sizes = strings(m.get("sizes"));
        if (sizes.length == 0) sizes = defaultSizes(category, gender);
        long price = number(m, "price", 0);
        // Accept both "sale" (the catalogue format) and "salePrice".
        long sale = number(m, "salePrice", number(m, "sale", 0));
        double rating = decimal(m, "rating", 0);
        int reviews = (int) number(m, "reviews", 0);
        int releaseRank = (int) number(m, "releaseRank", defaultRank);
        boolean isNew = bool(m, "isNew", false);
        String image = string(m, "image", "");
        String url = string(m, "url", "");
        if (price < 0 || sale < 0 || reviews < 0) throw new IllegalArgumentException("Negative price/reviews");
        return new Product(sku, name, category, gender, sport, description, colors, sizes,
                price, sale, rating, reviews, releaseRank, isNew, image, url);
    }

    /** Sizes are not in the scraped listing, so a standard size run per category is used (demo stock). */
    private static String[] defaultSizes(String category, String gender) {
        if (category.equals("Accessories")) return Seed.ONE;
        if (category.equals("Shoes")) return gender.equals("Kids") ? Seed.KID_SZ : Seed.SHOE_SZ;
        return Seed.CLOTH_SZ;
    }

    private static String string(Map<String, Object> m, String key, String fallback) {
        Object v = m.get(key);
        return v == null ? fallback : String.valueOf(v);
    }
    private static long number(Map<String, Object> m, String key, long fallback) {
        Object v = m.get(key);
        if (v == null || String.valueOf(v).isEmpty()) return fallback;
        return v instanceof Number ? ((Number) v).longValue() : Long.parseLong(String.valueOf(v));
    }
    private static double decimal(Map<String, Object> m, String key, double fallback) {
        Object v = m.get(key);
        if (v == null || String.valueOf(v).isEmpty()) return fallback;
        return v instanceof Number ? ((Number) v).doubleValue() : Double.parseDouble(String.valueOf(v));
    }
    private static boolean bool(Map<String, Object> m, String key, boolean fallback) {
        Object v = m.get(key);
        return v == null ? fallback : (v instanceof Boolean ? (Boolean) v : Boolean.parseBoolean(String.valueOf(v)));
    }
    private static String[] strings(Object value) {
        if (value == null) return new String[0];
        if (!(value instanceof List)) throw new IllegalArgumentException("Expected string array");
        List<?> list = (List<?>) value;
        String[] out = new String[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = String.valueOf(list.get(i));
        return out;
    }

    private static String toJson(Product p) {
        return "{"
            + field("sku", p.sku) + "," + field("name", p.name) + ","
            + field("category", p.category) + "," + field("gender", p.gender) + ","
            + field("sport", p.sport) + "," + field("description", p.description) + ","
            + "\"colors\":" + array(p.colors) + ","
            + "\"sizes\":" + array(p.sizes) + ","
            + "\"price\":" + p.price + ",\"sale\":" + p.salePrice + ","
            + "\"rating\":" + p.rating + ",\"reviews\":" + p.reviews + ","
            + "\"releaseRank\":" + p.releaseRank + ",\"isNew\":" + p.isNew + ","
            + field("image", p.image) + "," + field("url", p.url)
            + "}";
    }
    private static String field(String name, String value) {
        return quote(name) + ":" + quote(value);
    }
    private static String array(String[] values) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) b.append(',');
            b.append(quote(values[i]));
        }
        return b.append(']').toString();
    }
    private static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    /** Small JSON parser for objects, arrays, strings, numbers, booleans and null. */
    private static final class JsonParser {
        private final String s;
        private int p;
        JsonParser(String s) { this.s = s; }

        Object parse() {
            Object v = value();
            ws();
            if (p != s.length()) error("Trailing characters");
            return v;
        }
        private Object value() {
            ws();
            if (p >= s.length()) return error("Unexpected end");
            char c = s.charAt(p);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't' || c == 'f') return literal();
            if (c == 'n') { literal(); return null; }
            return number();
        }
        private Map<String, Object> object() {
            java.util.LinkedHashMap<String, Object> m = new java.util.LinkedHashMap<>();
            expect('{'); ws();
            if (take('}')) return m;
            do {
                ws();
                if (p >= s.length() || s.charAt(p) != '"') error("Expected object key");
                String key = string();
                expect(':');
                m.put(key, value());
                ws();
                if (take('}')) return m;
                expect(',');
            } while (true);
        }
        private List<Object> array() {
            List<Object> a = new ArrayList<>();
            expect('['); ws();
            if (take(']')) return a;
            do {
                a.add(value()); ws();
                if (take(']')) return a;
                expect(',');
            } while (true);
        }
        private String string() {
            expect('"');
            StringBuilder b = new StringBuilder();
            while (p < s.length()) {
                char c = s.charAt(p++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                if (p >= s.length()) error("Incomplete escape");
                char e = s.charAt(p++);
                switch (e) {
                    case '"': b.append('"'); break;
                    case '\\': b.append('\\'); break;
                    case '/': b.append('/'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'n': b.append('\n'); break;
                    case 'r': b.append('\r'); break;
                    case 't': b.append('\t'); break;
                    case 'u':
                        if (p + 4 > s.length()) error("Incomplete unicode escape");
                        b.append((char) Integer.parseInt(s.substring(p, p + 4), 16)); p += 4; break;
                    default: error("Invalid escape");
                }
            }
            return error("Unclosed string");
        }
        private Object number() {
            int start = p;
            if (take('-')) {}
            while (p < s.length() && Character.isDigit(s.charAt(p))) p++;
            if (take('.')) while (p < s.length() && Character.isDigit(s.charAt(p))) p++;
            if (p < s.length() && (s.charAt(p) == 'e' || s.charAt(p) == 'E')) {
                p++; if (p < s.length() && (s.charAt(p) == '+' || s.charAt(p) == '-')) p++;
                while (p < s.length() && Character.isDigit(s.charAt(p))) p++;
            }
            if (start == p) return error("Expected value");
            String n = s.substring(start, p);
            try { return n.indexOf('.') >= 0 || n.indexOf('e') >= 0 || n.indexOf('E') >= 0
                    ? Double.parseDouble(n) : Long.parseLong(n); }
            catch (NumberFormatException ex) { return error("Invalid number"); }
        }
        private Object literal() {
            if (s.startsWith("true", p)) { p += 4; return Boolean.TRUE; }
            if (s.startsWith("false", p)) { p += 5; return Boolean.FALSE; }
            if (s.startsWith("null", p)) { p += 4; return null; }
            return error("Invalid literal");
        }
        private void ws() { while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++; }
        private void expect(char c) { ws(); if (!take(c)) error("Expected '" + c + "'"); }
        private boolean take(char c) { if (p < s.length() && s.charAt(p) == c) { p++; return true; } return false; }
        private <T> T error(String message) { throw new IllegalArgumentException(message + " at character " + p); }
    }
}
