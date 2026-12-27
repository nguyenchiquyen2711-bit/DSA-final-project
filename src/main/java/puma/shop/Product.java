package puma.shop;

/** A sellable PUMA catalogue product. Prices are whole VND. salePrice == 0 means no sale. */
public final class Product {
    public final String sku, name, category, gender, sport, description;
    public final String[] colors, sizes;
    public final long price;
    public long salePrice;
    public final double rating;
    public final int reviews, releaseRank;
    public final boolean isNew;
    /** Optional external product image and product-page URLs. Empty when not verified/available. */
    public final String image, url;
    public int slot = -1;

    /** Backward-compatible constructor used by the original Seed and existing tests. */
    public Product(String sku, String name, String category, String gender, String sport, String description,
                   String[] colors, String[] sizes, long price, long salePrice, double rating, int reviews,
                   int releaseRank, boolean isNew) {
        this(sku, name, category, gender, sport, description, colors, sizes, price, salePrice,
                rating, reviews, releaseRank, isNew, "", "");
    }

    public Product(String sku, String name, String category, String gender, String sport, String description,
                   String[] colors, String[] sizes, long price, long salePrice, double rating, int reviews,
                   int releaseRank, boolean isNew, String image, String url) {
        this.sku = safe(sku);
        this.name = safe(name);
        this.category = safe(category);
        this.gender = safe(gender);
        this.sport = safe(sport);
        this.description = safe(description);
        this.colors = colors == null ? new String[0] : colors.clone();
        this.sizes = sizes == null ? new String[0] : sizes.clone();
        this.price = price;
        this.salePrice = salePrice;
        this.rating = rating;
        this.reviews = reviews;
        this.releaseRank = releaseRank;
        this.isNew = isNew;
        this.image = safe(image);
        this.url = safe(url);
    }

    private static String safe(String s) { return s == null ? "" : s; }

    public long effectivePrice() {
        return salePrice > 0 && salePrice < price ? salePrice : price;
    }

    public int discountPercent() {
        return effectivePrice() < price
                ? (int) Math.round(100.0 * (price - effectivePrice()) / price) : 0;
    }
}
