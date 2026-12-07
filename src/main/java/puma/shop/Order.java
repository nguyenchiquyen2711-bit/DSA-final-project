package puma.shop;

public final class Order {
    public static final String PLACED = "PLACED", CONFIRMED = "CONFIRMED", CANCELLED = "CANCELLED";

    public static final class Line {
        public final String sku, name, size; public final int qty; public final long unit;
        Line(String sku, String name, String size, int qty, long unit) { this.sku = sku; this.name = name; this.size = size; this.qty = qty; this.unit = unit; }
    }

    public final String id, userId, customer, phone, address, fulfillment, promo;
    public final Line[] lines;
    public final long subtotal, discount, shipping, total, createdAt;
    public String status = PLACED;

    Order(String id, String userId, String customer, String phone, String address, String fulfillment, String promo,
          Line[] lines, long subtotal, long discount, long shipping, long createdAt) {
        this.id = id; this.userId = userId; this.customer = customer; this.phone = phone; this.address = address;
        this.fulfillment = fulfillment; this.promo = promo; this.lines = lines; this.subtotal = subtotal;
        this.discount = discount; this.shipping = shipping; this.total = subtotal - discount + shipping; this.createdAt = createdAt;
    }

    public boolean pickup() { return !fulfillment.equals(Store.ONLINE); }
}
