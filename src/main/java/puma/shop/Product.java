package puma.shop;

public final class Product {
    public final String sku, name, category, gender, sport, description;
    public final String[] colors, sizes;
    public final long price;
    public long salePrice;
    public final double rating;
    public final int reviews, releaseRank;   // releaseRank: larger = newer
    public final boolean isNew;
    public int slot = -1;                    // dense index assigned by Catalog

    public Product(String sku, String name, String category, String gender, String sport, String description,
                   String[] colors, String[] sizes, long price, long salePrice, double rating, int reviews,
                   int releaseRank, boolean isNew) {
        this.sku = sku; this.name = name; this.category = category; this.gender = gender; this.sport = sport;
        this.description = description; this.colors = colors; this.sizes = sizes; this.price = price;
        this.salePrice = salePrice; this.rating = rating; this.reviews = reviews; this.releaseRank = releaseRank;
        this.isNew = isNew;
    }

    /** Price the customer actually pays. */
    public long effectivePrice() { return salePrice > 0 && salePrice < price ? salePrice : price; }
    public int discountPercent() { return effectivePrice() < price ? (int) Math.round(100.0 * (price - effectivePrice()) / price) : 0; }
}
