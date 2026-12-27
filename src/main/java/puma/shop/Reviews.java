package puma.shop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

/** Customer reviews per product. One review per account and product: posting again replaces the earlier one. */
public final class Reviews {
    public static final class Review {
        public final String sku, userId, name, text;
        public final int rating;
        public final long at;
        Review(String sku, String userId, String name, int rating, String text, long at) {
            this.sku = sku; this.userId = userId; this.name = name; this.rating = rating; this.text = text; this.at = at;
        }
    }

    private final HashMap<String, ArrayList<Review>> bySku = new HashMap<>();

    /** @return null on success, else an error message. */
    public synchronized String add(String sku, String userId, String name, int rating, String text) {
        if (rating < 1 || rating > 5) return "Điểm đánh giá phải từ 1 đến 5 sao.";
        text = text == null ? "" : text.trim();
        if (text.length() > 600) return "Nhận xét tối đa 600 ký tự.";
        ArrayList<Review> l = bySku.computeIfAbsent(sku, k -> new ArrayList<>());
        l.removeIf(r -> r.userId.equals(userId));
        l.add(new Review(sku, userId, name, rating, text, System.currentTimeMillis()));
        return null;
    }

    /** Newest first. */
    public synchronized Review[] list(String sku) {
        ArrayList<Review> l = bySku.get(sku);
        if (l == null) return new Review[0];
        Review[] a = l.toArray(new Review[0]);
        Arrays.sort(a, (x, y) -> Long.compare(y.at, x.at));
        return a;
    }

    public synchronized void dump(StringBuilder b) {
        for (ArrayList<Review> l : bySku.values())
            for (Review r : l)
                b.append("REVIEW\t").append(r.sku).append('\t').append(Tsv.esc(r.userId)).append('\t').append(Tsv.esc(r.name)).append('\t').append(r.rating)
                 .append('\t').append(r.at).append('\t').append(Tsv.esc(r.text)).append('\n');
    }

    /** REVIEW sku userId name rating at text */
    public synchronized void load(String[] f) {
        bySku.computeIfAbsent(f[1], k -> new ArrayList<>()).add(new Review(f[1], Tsv.unesc(f[2]), Tsv.unesc(f[3]), Integer.parseInt(f[4]), Tsv.unesc(f[6]), Long.parseLong(f[5])));
    }
}
