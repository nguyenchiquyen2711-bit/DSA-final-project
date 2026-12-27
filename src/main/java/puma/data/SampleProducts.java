package puma.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import puma.shop.Product;
import puma.shop.ProductDataStore;

/**
 * Thêm (hoặc gỡ) sản phẩm MẪU trong danh mục để thử tải và demo.
 *
 *   java -cp out puma.data.SampleProducts            thêm 1000 sản phẩm mẫu vào data/puma_products.jsonl
 *   java -cp out puma.data.SampleProducts 500        đặt số sản phẩm mẫu là 500
 *   java -cp out puma.data.SampleProducts 0          gỡ toàn bộ sản phẩm mẫu, chỉ còn sản phẩm thật
 *   java -cp out puma.data.SampleProducts 1000 --file data/khac.jsonl --seed 7
 *
 * Sản phẩm mẫu có SKU bắt đầu bằng "SMP" nên luôn nhận ra và gỡ được; chạy lại lệnh sẽ THAY bộ mẫu cũ
 * (cùng seed thì cho đúng cùng bộ mẫu). Sản phẩm thật (SKU khác) được giữ nguyên và luôn nằm trên cùng
 * khi sắp xếp "Mới nhất". Dữ liệu mẫu tự sinh, không phải dữ liệu chính thức của PUMA, không có ảnh
 * (giao diện dùng hình vẽ SVG thay thế).
 */
public final class SampleProducts {
    public static final String PREFIX = "SMP";
    private static final int NEW_PERCENT = 15, SALE_PERCENT = 30;

    private SampleProducts() {}

    // dòng sản phẩm: {tên dòng, loại (tiếng Việt), môn thể thao}
    static final String[][] SHOE = {
        {"Suede Classic", "thể thao", "Lifestyle"}, {"RS-X", "thể thao", "Lifestyle"}, {"Speedcat", "thể thao", "Motorsport"},
        {"Palermo", "thể thao", "Lifestyle"}, {"Carina", "thể thao", "Lifestyle"}, {"Mayze", "thể thao đế cao", "Lifestyle"},
        {"Deviate NITRO", "chạy bộ", "Running"}, {"Velocity NITRO", "chạy bộ", "Running"}, {"Magnify NITRO", "chạy bộ", "Running"},
        {"Fast-R NITRO", "chạy bộ", "Running"}, {"Future Rider", "thể thao", "Lifestyle"}, {"FUTURE", "bóng đá", "Football"},
        {"KING", "bóng đá", "Football"}, {"ULTRA", "bóng đá", "Football"}, {"Rebound", "bóng rổ", "Basketball"},
        {"Scend Pro", "tập luyện", "Training"}, {"Fuse", "tập luyện", "Training"}, {"Ignite", "golf", "Golf"},
        {"Drift Cat", "đua xe", "Motorsport"}};
    static final String[][] CLOTH = {   // {dòng, loại, môn}
        {"Essentials", "Áo thun", "Lifestyle"}, {"Power", "Áo hoodie", "Lifestyle"}, {"Run Favorite", "Quần short chạy bộ", "Running"},
        {"Train All Day", "Quần short tập luyện", "Training"}, {"Windbreaker", "Áo khoác gió", "Lifestyle"},
        {"Fit", "Quần legging", "Training"}, {"Iconic T7", "Bộ đồ thể thao", "Lifestyle"}, {"teamLIGA", "Áo đấu bóng đá", "Football"},
        {"Golf", "Áo polo", "Golf"}, {"Classics", "Áo nỉ", "Lifestyle"}, {"Run Cloudspun", "Áo chạy bộ", "Running"},
        {"Hoops", "Áo bóng rổ", "Basketball"}};
    static final String[][] ACC = {
        {"Phase", "Ba lô", "Lifestyle"}, {"Core", "Mũ lưỡi trai", "Lifestyle"}, {"Sport", "Tất cổ ngắn", "Training"},
        {"Academy", "Túi tập gym", "Training"}, {"Essentials", "Mũ bucket", "Lifestyle"}, {"Orbita", "Bóng đá", "Football"},
        {"Phase", "Túi đeo chéo", "Lifestyle"}, {"Run", "Mũ chạy bộ", "Running"}};
    static final String[] VARIANT = {"", "", "", " 2", " 3", " II", " Pro", " Elite", " Lite", " SE"};
    static final String[] COLORS = {"Black", "White", "Red", "Blue", "Navy", "Grey", "Green", "Pink", "Yellow", "Orange"};
    static final String[] GENDERS = {"Men", "Women", "Unisex"};
    static final String[] SHOE_SZ = {"38", "39", "40", "41", "42", "43", "44", "45"};
    static final String[] CLOTH_SZ = {"XS", "S", "M", "L", "XL", "XXL"}, ONE = {"One Size"};
    static final int[] DISCOUNTS = {10, 15, 20, 25, 30, 40, 50};
    static final String[] FEAT_SHOE = {"đệm giữa êm ái", "lớp lưới thoáng khí", "da lộn mềm", "vật liệu tái chế", "đế xốp siêu nhẹ",
        "đế cao su bền bỉ", "cổ giày có đệm", "phong cách retro", "công nghệ đệm NITRO phản hồi tốt", "logo PUMA Cat đặc trưng"};
    static final String[] FEAT_CLOTH = {"vải dryCELL thấm hút mồ hôi", "chất liệu tái chế", "form ôm co giãn", "form regular thoải mái",
        "lớp phủ chống nước", "đường may phẳng không cộm", "logo PUMA Cat đặc trưng", "chất vải mềm mại"};
    static final String[] FEAT_ACC = {"chất liệu bền bỉ", "thiết kế gọn nhẹ", "logo PUMA Cat đặc trưng", "đường may chắc chắn",
        "dễ phối đồ hằng ngày", "ngăn chứa tiện dụng"};

    /** Sinh n sản phẩm mẫu, cùng seed thì cùng kết quả. SKU: SMP000001... ; releaseRank tạm bằng thứ tự sinh. */
    public static Product[] generate(int n, long seed) {
        Random r = new Random(seed);
        Product[] out = new Product[n];
        Set<String> names = new HashSet<>();
        for (int i = 0; i < n; i++) {
            int kind = r.nextInt(100);
            String cat = kind < 48 ? "Shoes" : kind < 90 ? "Clothing" : "Accessories";
            String[][] pool = cat.equals("Shoes") ? SHOE : cat.equals("Clothing") ? CLOTH : ACC;
            String[] t = pool[r.nextInt(pool.length)];
            String gender = cat.equals("Accessories") ? "Unisex" : GENDERS[r.nextInt(GENDERS.length)];
            if (t[1].equals("Quần legging")) gender = "Women";
            String c1 = COLORS[r.nextInt(COLORS.length)], c2 = COLORS[r.nextInt(COLORS.length)];
            String[] colors = c1.equals(c2) ? new String[]{c1} : new String[]{c1, c2};
            String[] sizes = cat.equals("Accessories") ? ONE : cat.equals("Shoes") ? SHOE_SZ : CLOTH_SZ;
            String sku = String.format("%s%06d", PREFIX, i + 1);
            String vn = gender.equals("Men") ? "Nam" : gender.equals("Women") ? "Nữ" : "Unisex";

            String name;
            if (cat.equals("Shoes")) name = "Giày " + t[1] + " PUMA " + t[0] + VARIANT[r.nextInt(VARIANT.length)] + " " + vn;
            else if (cat.equals("Clothing")) name = t[1] + " PUMA " + t[0] + VARIANT[r.nextInt(VARIANT.length)] + " " + vn;
            else name = t[1] + " PUMA " + t[0] + VARIANT[r.nextInt(VARIANT.length)];
            if (!names.add(name)) {                       // trùng tên: thêm màu chủ đạo, vẫn trùng thì thêm số
                name = name + " – " + c1;
                if (!names.add(name)) name = name + " " + (i + 1);
            }

            boolean isNew = r.nextInt(100) < NEW_PERCENT;
            long base = cat.equals("Shoes") ? 1_200_000 + r.nextInt(3_800_000)
                    : cat.equals("Clothing") ? 390_000 + r.nextInt(2_100_000) : 190_000 + r.nextInt(1_300_000);
            long price = base / 10_000 * 10_000;
            // hàng mới về thì không giảm giá
            long sale = 0;
            if (!isNew && r.nextInt(100) < SALE_PERCENT)
                sale = price * (100 - DISCOUNTS[r.nextInt(DISCOUNTS.length)]) / 100 / 10_000 * 10_000;
            double rating = 0; int reviews = 0;
            if (!isNew && r.nextInt(100) < 70) {
                rating = Math.round((3.6 + r.nextDouble() * 1.4) * 10) / 10.0;
                reviews = 1 + (int) (r.nextDouble() * r.nextDouble() * 600);
            }

            String[] feats = cat.equals("Shoes") ? FEAT_SHOE : cat.equals("Clothing") ? FEAT_CLOTH : FEAT_ACC;
            String f1 = feats[r.nextInt(feats.length)], f2 = feats[r.nextInt(feats.length)];
            String who = gender.equals("Men") ? "nam" : gender.equals("Women") ? "nữ" : "mọi giới tính";
            String desc = t[1] + " PUMA " + t[0] + " dành cho " + who + ", thiết kế cho " + sportVn(t[2]) + ". Điểm nổi bật: "
                    + f1 + (f1.equals(f2) ? "" : ", " + f2) + ".";
            out[i] = new Product(sku, name, cat, gender, t[2], desc, colors, sizes, price, sale, rating, reviews, i, isNew, "", "");
        }
        return out;
    }

    private static String sportVn(String sport) {
        switch (sport) {
            case "Running": return "chạy bộ";
            case "Football": return "bóng đá";
            case "Training": return "tập luyện";
            case "Golf": return "golf";
            case "Basketball": return "bóng rổ";
            case "Motorsport": return "phong cách đua xe";
            default: return "phong cách hằng ngày";
        }
    }

    public static boolean isSample(Product p) { return p.sku.startsWith(PREFIX); }

    /** Gộp: sản phẩm thật (giữ thứ tự mới -> cũ) rồi tới sản phẩm mẫu; releaseRank được đánh lại theo thứ tự này. */
    public static Product[] merge(Product[] existing, Product[] samples) {
        List<Product> real = new ArrayList<>();
        for (Product p : existing) if (!isSample(p)) real.add(p);
        real.sort((a, b) -> Integer.compare(b.releaseRank, a.releaseRank));   // sắp xếp ổn định
        List<Product> all = new ArrayList<>(real);
        all.addAll(Arrays.asList(samples));
        Product[] out = new Product[all.size()];
        for (int i = 0; i < out.length; i++) {
            Product p = all.get(i);
            int rank = out.length - 1 - i;
            Product q = new Product(p.sku, p.name, p.category, p.gender, p.sport, p.description, p.colors, p.sizes,
                    p.price, p.salePrice, p.rating, p.reviews, rank, p.isNew, p.image, p.url);
            out[i] = q;
        }
        return out;
    }

    public static void main(String[] args) throws IOException {
        int count = 1000; long seed = 2026; Path file = Path.of("data", "puma_products.jsonl");
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--file") && i + 1 < args.length) file = Path.of(args[++i]);
            else if (args[i].equals("--seed") && i + 1 < args.length) seed = Long.parseLong(args[++i]);
            else if (args[i].matches("\\d{1,6}")) count = Integer.parseInt(args[i]);
            else { System.out.println("Usage: java -cp out puma.data.SampleProducts [count] [--file path] [--seed N]   (count 0 removes the samples)"); return; }
        }
        Product[] existing = Files.exists(file) ? ProductDataStore.load(file) : new Product[0];
        if (Files.exists(file)) {
            Path bak = Path.of(file + ".bak");
            if (!Files.exists(bak)) { Files.copy(file, bak, StandardCopyOption.COPY_ATTRIBUTES); System.out.println("backup of the original file: " + bak); }
        }
        Product[] merged = merge(existing, generate(count, seed));
        ProductDataStore.save(file, merged);
        int real = 0, isNew = 0, sale = 0;
        for (Product p : merged) { if (!isSample(p)) real++; if (p.isNew) isNew++; if (p.discountPercent() > 0) sale++; }
        System.out.printf("wrote %s: %d products (%d real + %d sample), %d new arrivals, %d on sale%n",
                file, merged.length, real, merged.length - real, isNew, sale);
    }
}
