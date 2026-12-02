package puma.model;


public final class Document {

    // Original search fields
    public final String id;
    public final String title;
    public final String description;
    public final String content;

    // Product identity
    public final String productId;
    public final String sku;
    public final String skuType;

    // Brand and market
    public final String brand;
    public final String market;

    // Product classification
    public final String name;
    public final String category;
    public final String subcategory;
    public final String gender;
    public final String collection;
    public final String color;

    // Pricing
    public final long price;
    public final long originalPrice;
    public final String currency;

    // Product status
    public final String listingStatus;
    public final String availability;

    // Product links
    public final String imageUrl;
    public final String productUrl;
    public final String sourceUrl;
    public final String lastChecked;


    public Document(
            String id,
            String title,
            String description,
            String content) {

        this(
            id, title, description, content,
            "", "", "",
            "", "",
            title, "", "", "", "", "",
            -1, -1, "",
            "", "",
            "", "", "", ""
        );
    }


    public Document(
            String id,
            String title,
            String description,
            String content,
            String productId,
            String sku,
            String skuType,
            String brand,
            String market,
            String name,
            String category,
            String subcategory,
            String gender,
            String collection,
            String color,
            long price,
            long originalPrice,
            String currency,
            String listingStatus,
            String availability,
            String imageUrl,
            String productUrl,
            String sourceUrl,
            String lastChecked) {

        this.id = safe(id);
        this.title = safe(title);
        this.description = safe(description);
        this.content = safe(content);

        this.productId = safe(productId);
        this.sku = safe(sku);
        this.skuType = safe(skuType);

        this.brand = safe(brand);
        this.market = safe(market);

        this.name = safe(name);
        this.category = safe(category);
        this.subcategory = safe(subcategory);
        this.gender = safe(gender);
        this.collection = safe(collection);
        this.color = safe(color);

        this.price = price;
        this.originalPrice = originalPrice;
        this.currency = safe(currency);

        this.listingStatus = safe(listingStatus);
        this.availability = safe(availability);

        this.imageUrl = safe(imageUrl);
        this.productUrl = safe(productUrl);
        this.sourceUrl = safe(sourceUrl);
        this.lastChecked = safe(lastChecked);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }


    public String field(int f) {
        return f == 0 ? title
             : f == 1 ? description
             : content;
    }
}
