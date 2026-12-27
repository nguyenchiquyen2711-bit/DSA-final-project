package puma.shop;

import java.util.Random;

/** Deterministic sample catalogue + stores (sample data, not official PUMA data). */
public final class Seed {
    private Seed() {}

    static final String[][] SHOE = {   // line, type, sport
        {"Suede Classic", "sneakers", "Lifestyle"}, {"RS-X", "sneakers", "Lifestyle"}, {"Speedcat", "sneakers", "Motorsport"},
        {"Palermo", "sneakers", "Lifestyle"}, {"Carina", "sneakers", "Lifestyle"}, {"Mayze", "platform sneakers", "Lifestyle"},
        {"Deviate Nitro", "running shoes", "Running"}, {"Velocity Nitro", "running shoes", "Running"},
        {"Magnify Nitro", "running shoes", "Running"}, {"Fast-R Nitro", "running shoes", "Running"},
        {"Future Rider", "sneakers", "Lifestyle"}, {"Future 7", "football boots", "Football"}, {"King", "football boots", "Football"},
        {"Ultra", "football boots", "Football"}, {"Rebound", "basketball shoes", "Basketball"}, {"Scend Pro", "training shoes", "Training"},
        {"Fuse", "training shoes", "Training"}, {"Ignite", "golf shoes", "Golf"}, {"Drift Cat", "motorsport shoes", "Motorsport"}};
    static final String[][] CLOTH = {
        {"Essentials", "t-shirt", "Lifestyle"}, {"Power", "hoodie", "Lifestyle"}, {"Run Favorite", "running shorts", "Running"},
        {"Train All Day", "training shorts", "Training"}, {"Windbreaker", "jacket", "Lifestyle"}, {"Fit", "leggings", "Training"},
        {"Iconic T7", "tracksuit", "Lifestyle"}, {"teamLIGA", "football jersey", "Football"}, {"Golf Polo", "polo shirt", "Golf"},
        {"Classics", "sweatshirt", "Lifestyle"}};
    static final String[][] ACC = {
        {"Phase", "backpack", "Lifestyle"}, {"Core", "cap", "Lifestyle"}, {"Sport", "crew socks", "Training"},
        {"Academy", "gym bag", "Training"}, {"Essentials", "bucket hat", "Lifestyle"}, {"Neymar Jr", "football", "Football"}};
    static final String[] COLORS = {"Black", "White", "Red", "Blue", "Navy", "Grey", "Green", "Pink", "Yellow", "Orange"};
    static final String[] GENDER = {"Men", "Women", "Kids", "Unisex"};
    static final String[] FEAT = {"cushioned midsole", "breathable mesh upper", "soft suede upper", "recycled materials",
        "lightweight foam", "durable rubber outsole", "moisture-wicking dryCELL fabric", "padded collar", "retro styling",
        "responsive NITRO cushioning", "water-resistant finish", "stretch fit", "regular fit", "iconic PUMA Cat logo"};
    static final String[] SHOE_SZ = {"38", "39", "40", "41", "42", "43", "44", "45"}, KID_SZ = {"28", "29", "30", "31", "32", "33", "34", "35"};
    static final String[] CLOTH_SZ = {"XS", "S", "M", "L", "XL", "XXL"}, ONE = {"One Size"};

    public static Product[] products(int n, long seed) {
        Random r = new Random(seed);
        Product[] out = new Product[n];
        for (int i = 0; i < n; i++) {
            int kind = r.nextInt(100);
            String cat = kind < 50 ? "Shoes" : kind < 85 ? "Clothing" : "Accessories";
            String[][] pool = cat.equals("Shoes") ? SHOE : cat.equals("Clothing") ? CLOTH : ACC;
            String[] t = pool[r.nextInt(pool.length)];
            String gender = cat.equals("Accessories") ? "Unisex" : GENDER[r.nextInt(GENDER.length)];
            String c1 = COLORS[r.nextInt(COLORS.length)], c2 = COLORS[r.nextInt(COLORS.length)];
            String[] colors = c1.equals(c2) ? new String[]{c1} : new String[]{c1, c2};
            String[] sizes = cat.equals("Accessories") ? ONE : cat.equals("Shoes") ? (gender.equals("Kids") ? KID_SZ : SHOE_SZ) : CLOTH_SZ;
            long base = cat.equals("Shoes") ? 1_500_000 + r.nextInt(3_000_000) : cat.equals("Clothing") ? 450_000 + r.nextInt(2_300_000) : 250_000 + r.nextInt(1_250_000);
            long price = base / 10_000 * 10_000;
            long sale = r.nextInt(100) < 25 ? price * (70 + r.nextInt(16)) / 100 / 10_000 * 10_000 : 0;
            String name = "PUMA " + t[0] + " " + c1 + " " + t[1] + (gender.equals("Unisex") ? "" : " – " + gender);
            String desc = t[1].substring(0, 1).toUpperCase() + t[1].substring(1) + " for " + gender.toLowerCase() + " with "
                    + FEAT[r.nextInt(FEAT.length)] + " and " + FEAT[r.nextInt(FEAT.length)] + ". Designed for " + t[2].toLowerCase() + ".";
            double rating = Math.round((3.4 + r.nextDouble() * 1.6) * 10) / 10.0;
            out[i] = new Product(String.format("PM%06d", i + 1), name, cat, gender, t[2], desc, colors, sizes, price, sale,
                    rating, 3 + (int) (r.nextDouble() * r.nextDouble() * 900), i, r.nextInt(100) < 15);
        }
        return out;
    }

    public static Store[] stores() {
        String[] std = {"Click & Collect", "Free returns", "Size exchange"};
        return new Store[]{
            new Store("HCM01", "PUMA Saigon Centre", "Ho Chi Minh City", "65 Le Loi, District 1", "028 0000 0001", "09:30–22:00", 10.7731, 106.7005, std),
            new Store("HCM02", "PUMA Landmark 81", "Ho Chi Minh City", "720A Dien Bien Phu, Binh Thanh", "028 0000 0002", "09:30–22:00", 10.7950, 106.7218, std),
            new Store("HCM03", "PUMA Crescent Mall", "Ho Chi Minh City", "101 Ton Dat Tien, District 7", "028 0000 0003", "10:00–22:00", 10.7290, 106.7190, std),
            new Store("HCM04", "PUMA Aeon Tan Phu", "Ho Chi Minh City", "30 Bo Bao Tan Thang, Tan Phu", "028 0000 0004", "09:30–22:00", 10.8020, 106.6180, new String[]{"Click & Collect", "Free returns"}),
            new Store("HCM05", "PUMA Thu Duc Outlet", "Ho Chi Minh City", "216 Vo Van Ngan, Thu Duc", "028 0000 0005", "09:00–21:30", 10.8500, 106.7690, new String[]{"Outlet prices", "Click & Collect"}),
            new Store("HAN01", "PUMA Trang Tien Plaza", "Ha Noi", "24 Hai Ba Trung, Hoan Kiem", "024 0000 0006", "09:30–22:00", 21.0245, 105.8560, std),
            new Store("HAN02", "PUMA Royal City", "Ha Noi", "72A Nguyen Trai, Thanh Xuan", "024 0000 0007", "09:30–22:00", 21.0020, 105.8150, std),
            new Store("HAN03", "PUMA Aeon Long Bien", "Ha Noi", "27 Co Linh, Long Bien", "024 0000 0008", "09:30–22:00", 21.0270, 105.8990, new String[]{"Click & Collect", "Free returns"}),
            new Store("DAD01", "PUMA Vincom Da Nang", "Da Nang", "910A Ngo Quyen, Son Tra", "0236 000 0009", "09:30–22:00", 16.0720, 108.2290, std),
            new Store("HPH01", "PUMA Aeon Hai Phong", "Hai Phong", "10 Duong Chu Van An, Le Chan", "0225 000 0010", "09:30–22:00", 20.8450, 106.6880, new String[]{"Click & Collect"}),
            new Store("CTH01", "PUMA Vincom Can Tho", "Can Tho", "209 30/4, Ninh Kieu", "0292 000 0011", "09:30–21:30", 10.0450, 105.7840, new String[]{"Click & Collect", "Free returns"}),
        };
    }

    /** Fills online stock (5-40 per size) and a random subset of stores (0-12 per size). */
    public static void stock(Inventory inv, Product[] ps, Store[] stores, long seed) {
        Random r = new Random(seed);
        for (Product p : ps) {
            for (String sz : p.sizes) inv.set(Store.ONLINE, p.sku, sz, 5 + r.nextInt(36));
            for (Store s : stores) if (r.nextInt(100) < 70)
                for (String sz : p.sizes) inv.set(s.id, p.sku, sz, r.nextInt(100) < 25 ? 0 : 1 + r.nextInt(12));
        }
    }
}
