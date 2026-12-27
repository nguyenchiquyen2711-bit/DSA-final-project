package puma.shop;

/** Promo codes (sample rules). Discount is computed on the subtotal; FREESHIP only removes the delivery fee. */
public final class Promo {
    private Promo() {}

    public static final long FREE_SHIP_THRESHOLD = 1_500_000, SHIP_FEE = 30_000;

    /** @return message when the code is invalid for this subtotal, else null. */
    public static String check(String code, long subtotal) {
        if (code == null || code.isEmpty()) return null;
        switch (code) {
            case "PUMA10": case "FREESHIP": return null;
            case "WELCOME100": return subtotal >= 1_000_000 ? null : "Mã WELCOME100 áp dụng cho đơn hàng từ 1.000.000₫.";
            default: return "Mã khuyến mãi không hợp lệ.";
        }
    }

    public static long discount(String code, long subtotal) {
        if (check(code, subtotal) != null || code == null) return 0;
        if (code.equals("PUMA10")) return subtotal / 10;
        if (code.equals("WELCOME100")) return 100_000;
        return 0;
    }

    public static long shipping(String code, long afterDiscount, boolean pickup) {
        if (pickup || "FREESHIP".equals(code) || afterDiscount >= FREE_SHIP_THRESHOLD) return 0;
        return SHIP_FEE;
    }
}
