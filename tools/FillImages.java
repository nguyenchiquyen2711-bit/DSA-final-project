import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Gán LINK ảnh có sẵn trong chính file JSONL cho các sản phẩm chưa có ảnh.
 * Không tải ảnh, không gọi mạng: chỉ chép chuỗi URL từ sản phẩm này sang sản phẩm khác.
 * Không cần thư viện ngoài (Java 11+).
 *
 * Chạy:
 *   java FillImages.java products.jsonl products_filled.jsonl
 *
 * Hoặc biên dịch:
 *   javac FillImages.java
 *   java FillImages products.jsonl products_filled.jsonl
 *
 * Quy tắc chọn ảnh (ưu tiên từ trên xuống):
 *   1. cùng category + cùng sport + giới tính tương thích
 *   2. cùng category + cùng sport
 *   3. cùng category + giới tính tương thích
 *   4. cùng category
 * Không có sản phẩm nào cùng category có ảnh (vd. phụ kiện) thì để trống.
 *
 * Sản phẩm được gán ảnh sẽ có thêm 3 trường:
 *   imageIsPlaceholder: true
 *   imageSourceSku:     SKU của sản phẩm cho mượn ảnh
 *   imageMatchLevel:    1..4 (càng nhỏ càng khớp)
 * Trường "url" (link trang sản phẩm) được giữ nguyên.
 */
public class FillImages {

    static class Row {
        String line;
        String sku, category, gender, sport, image;

        Row(String line) {
            this.line = line;
            this.sku = str(line, "sku");
            this.category = str(line, "category");
            this.gender = str(line, "gender");
            this.sport = str(line, "sport");
            this.image = str(line, "image");
        }

        boolean hasImage() {
            return image != null && !image.isEmpty();
        }
    }

    /** Lấy giá trị chuỗi của một khóa trong 1 dòng JSON phẳng. Trả về null nếu không có. */
    static String str(String json, String key) {
        String needle = "\"" + key + "\":\"";
        int i = json.indexOf(needle);
        if (i < 0) return null;
        i += needle.length();
        StringBuilder sb = new StringBuilder();
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                sb.append(c).append(json.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '"') break;
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    static boolean genderOk(String target, String donor) {
        return target.equals(donor) || target.equals("Unisex") || donor.equals("Unisex");
    }

    static final Map<String, Integer> counters = new HashMap<>();

    /** Chọn xoay vòng trong nhóm để ảnh không bị lặp một kiểu. */
    static Row pick(List<Row> pool, String key) {
        int n = counters.merge(key, 1, Integer::sum) - 1;
        return pool.get(n % pool.size());
    }

    static List<Row> filter(List<Row> donors, String cat, String sport, String gender,
                            boolean sameSport, boolean sameGender, boolean compatGender) {
        List<Row> out = new ArrayList<>();
        for (Row d : donors) {
            if (!d.category.equals(cat)) continue;
            if (sameSport && !d.sport.equals(sport)) continue;
            if (sameGender && !d.gender.equals(gender)) continue;
            if (compatGender && !genderOk(gender, d.gender)) continue;
            out.add(d);
        }
        return out;
    }

    public static void main(String[] args) throws IOException {
        System.setOut(new PrintStream(System.out, true, "UTF-8"));
        System.setErr(new PrintStream(System.err, true, "UTF-8"));
        if (args.length != 2) {
            System.err.println("Dùng: java FillImages.java input.jsonl output.jsonl");
            System.exit(1);
        }
        Path src = Paths.get(args[0]);
        Path dst = Paths.get(args[1]);

        List<Row> rows = new ArrayList<>();
        for (String line : Files.readAllLines(src, StandardCharsets.UTF_8)) {
            if (!line.trim().isEmpty()) rows.add(new Row(line));
        }

        List<Row> donors = new ArrayList<>();
        for (Row r : rows) if (r.hasImage()) donors.add(r);
        if (donors.isEmpty()) {
            System.err.println("Không có sản phẩm nào có ảnh để làm nguồn.");
            System.exit(1);
        }

        Map<String, Integer> stats = new TreeMap<>();
        List<String> output = new ArrayList<>();

        for (Row r : rows) {
            if (r.hasImage() || r.category == null) {
                output.add(r.line);
                continue;
            }
            String cat = r.category, sport = r.sport, gender = r.gender;
            Row chosen = null;
            int level = 0;

            // Mức 1: cùng category + sport, ưu tiên đúng giới tính rồi mới tới Unisex
            List<Row> pool = filter(donors, cat, sport, gender, true, true, false);
            if (!pool.isEmpty()) {
                chosen = pick(pool, "L1e|" + cat + "|" + sport + "|" + gender);
                level = 1;
            } else {
                pool = filter(donors, cat, sport, gender, true, false, true);
                if (!pool.isEmpty()) {
                    chosen = pick(pool, "L1c|" + cat + "|" + sport + "|" + gender);
                    level = 1;
                }
            }
            // Mức 2: cùng category + sport
            if (chosen == null) {
                pool = filter(donors, cat, sport, gender, true, false, false);
                if (!pool.isEmpty()) {
                    chosen = pick(pool, "L2|" + cat + "|" + sport);
                    level = 2;
                }
            }
            // Mức 3: cùng category + giới tính tương thích
            if (chosen == null) {
                pool = filter(donors, cat, sport, gender, false, false, true);
                if (!pool.isEmpty()) {
                    chosen = pick(pool, "L3|" + cat + "|" + gender);
                    level = 3;
                }
            }
            // Mức 4: cùng category
            if (chosen == null) {
                pool = filter(donors, cat, sport, gender, false, false, false);
                if (!pool.isEmpty()) {
                    chosen = pick(pool, "L4|" + cat);
                    level = 4;
                }
            }

            if (chosen == null) {
                stats.merge("không có nguồn (" + cat + ")", 1, Integer::sum);
                output.add(r.line);
                continue;
            }

            // Thay "image":"" bằng link mượn, rồi thêm 3 trường đánh dấu trước dấu } cuối
            String updated = r.line.replace("\"image\":\"\"", "\"image\":\"" + chosen.image + "\"");
            int end = updated.lastIndexOf('}');
            String extra = ",\"imageIsPlaceholder\":true"
                    + ",\"imageSourceSku\":\"" + chosen.sku + "\""
                    + ",\"imageMatchLevel\":" + level;
            updated = updated.substring(0, end) + extra + updated.substring(end);

            output.add(updated);
            stats.merge("mức " + level, 1, Integer::sum);
        }

        Files.write(dst, output, StandardCharsets.UTF_8);

        System.out.println("Tổng sản phẩm: " + rows.size() + " | có ảnh gốc: " + donors.size());
        for (Map.Entry<String, Integer> e : stats.entrySet()) {
            System.out.println("  " + e.getKey() + ": " + e.getValue());
        }
        System.out.println("Đã ghi: " + dst);
    }
}
