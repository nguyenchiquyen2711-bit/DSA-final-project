package puma;

import java.util.*;
import puma.model.Document;
import puma.search.*;

/** Dependency-free correctness tests. Run: java -cp out puma.SelfTest */
public final class SelfTest {
    static int pass, fail;

    static void check(boolean ok, String name) {
        if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); }
    }

    static String ids(SearchResult r) {
        StringBuilder b = new StringBuilder();
        for (SearchResult.Hit h : r.hits) b.append(b.length() > 0 ? "," : "").append(h.id);
        return b.toString();
    }

    static Document d(String id, String t, String de, String c) { return new Document(id, t, de, c); }

    public static void main(String[] args) {
        controlled();
        accentsAndTypos();
        randomVsOracle();
        bench();
        System.out.println("passed " + pass + ", failed " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    static void bench() {
        Bench b = Bench.run(3000);
        check(b.allSame, "Bench 3.000 tài liệu: chỉ mục khớp quét tuần tự");
        check(b.sameAfterUpdates, "Bench: vẫn khớp sau khi thêm, sửa, xoá tài liệu");
    }

    static void accentsAndTypos() {
        SearchEngine e = new SearchEngine();
        e.add(d("A1", "Giày chạy bộ Speedcat", "Đế êm, bền", "Đen trắng"));
        e.add(d("A2", "Áo thun Ferrari", "Vải mềm", "giay phu kien"));
        check(e.search("giay ", 5).totalMatches == 2 && ids(e.search("giay ", 5)).equals(ids(e.search("giày ", 5))), "không dấu cho cùng kết quả với có dấu");
        check(e.search("GIÀY ", 5).totalMatches == 2, "chữ hoa và dấu");
        check(e.search("den ", 5).totalMatches == 1, "đ gấp thành d");
        check(e.search("gia\u0300y ", 5).totalMatches == 2, "dấu tách rời (NFD) giống dấu gộp");
        check(e.search("giay ", 5).hits[0].titleHtml.contains("<mark>Giày</mark>"), "tô sáng đúng chữ gốc có dấu");
        check(BruteForceSearcher.diff(e.search("giay ", 10), BruteForceSearcher.search(e.store(), "giay ", 10)) == null, "không dấu khớp quét tuần tự");
        check(e.search("speedcta", 5).totalMatches == 0 && "speedcat".equals(e.didYouMean("speedcta")), "sửa lỗi đảo hai chữ");
        check("ferrari ".equals(e.didYouMean("ferari ")), "sửa lỗi thiếu chữ");
        check(e.didYouMean("giay chay ") == null, "từ đúng không bị sửa");
        check(e.suggest("gi", 3).length == 1 && e.suggest("gi", 3)[0].equals("giày"), "gợi ý giữ nguyên dấu");
    }

    static void controlled() {
        SearchEngine e = new SearchEngine();
        e.add(d("T1", "Alpha Runner", "plain description", "nothing special here"));
        e.add(d("D1", "Plain title", "The alpha desc", "other body words"));
        e.add(d("B1", "Plain title", "plain description", "alpha inside the body only"));

        SearchResult r = e.search("alpha ", 10);
        check(ids(r).equals("T1,D1,B1"), "ranking title > description > body");
        check(r.hits[0].fieldMask == 1 && r.hits[1].fieldMask == 2 && r.hits[2].fieldMask == 4, "matched fields per hit");
        check(ids(e.search("runner ", 5)).equals("T1"), "title-only match");
        check(ids(e.search("desc ", 5)).equals("D1"), "description-only match");
        check(ids(e.search("insid", 5)).equals("B1"), "body-only match via prefix");
        check(e.search("insid", 5).hits[0].snippetField == 2, "body snippet used");

        e.add(d("M1", "Binary", "x", "search on sorted arrays"));
        e.add(d("M2", "Binary", "x", "nothing"));
        check(ids(e.search("binary search ", 5)).equals("M1"), "AND across different fields");
        check(ids(e.search("binary sea", 5)).equals("M1"), "completed word + typing prefix");
        check(ids(e.search("binary sear", 5)).equals("M1"), "prefix typing, one more char");
        check(ids(e.search("binary seaz", 5)).isEmpty(), "prefix with no expansion");
        check(ids(e.search("BINARY SEA", 5)).equals("M1"), "case-insensitive");
        check(ids(e.search("binary", 5)).equals("M1,M2") || ids(e.search("binary", 5)).equals("M2,M1"), "single prefix word");

        SearchEngine t = new SearchEngine();
        t.add(d("Z2", "same", "", ""));
        t.add(d("A9", "same", "", ""));
        check(ids(t.search("same ", 5)).equals("A9,Z2"), "tie -> smaller id first");

        check(e.search("", 5).hits.length == 0 && e.search("   ", 5).hits.length == 0 && e.search("!!! ", 5).hits.length == 0, "empty / punctuation queries");
        check(e.add(d("E1", "", "", "")), "document with empty fields");
        check(!e.add(d("E1", "x", "x", "x")), "duplicate id rejected");
        check(!e.add(d("", "x", "x", "x")), "empty id rejected");

        e.update(d("B1", "Plain title", "plain description", "gamma replaced the text"));
        check(!ids(e.search("alpha ", 10)).contains("B1"), "update removes old terms");
        check(ids(e.search("gam", 5)).equals("B1"), "update adds new terms incrementally");
        check(e.delete("D1") && !ids(e.search("alpha ", 10)).contains("D1"), "delete");
        check(!e.delete("D1"), "delete twice");
        check(e.add(d("D1", "again", "", "alpha back")) && ids(e.search("alpha ", 10)).contains("D1"), "re-add deleted id");

        SearchEngine c = new SearchEngine();
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 300; i++) big.append("zz ");
        c.add(d("C1", "", "", big.toString()));
        check(c.search("zz ", 1).hits[0].score == 255, "tf capped at 255");
    }

    static final String[] SYL = {"ka", "ko", "ki", "ra", "ro", "ri"};

    static String word(Random r) {
        StringBuilder b = new StringBuilder();
        for (int i = 1 + r.nextInt(3); i > 0; i--) b.append(SYL[r.nextInt(SYL.length)]);
        return b.toString();
    }

    static String text(Random r, int maxWords) {
        StringBuilder b = new StringBuilder();
        for (int i = r.nextInt(maxWords + 1); i > 0; i--) b.append(word(r)).append(r.nextInt(8) == 0 ? ", " : " ");
        return b.toString();
    }

    static String query(Random r) {
        StringBuilder b = new StringBuilder();
        int n = 1 + r.nextInt(3);
        for (int i = 0; i < n; i++) {
            String w = word(r);
            if (i == n - 1 && r.nextBoolean()) b.append(w, 0, 1 + r.nextInt(w.length()));
            else b.append(w).append(' ');
        }
        return b.toString();
    }

    static void compare(SearchEngine e, Random r, int queries, String label) {
        int bad = 0;
        for (int i = 0; i < queries; i++) {
            String q = query(r);
            int k = 1 + r.nextInt(20);
            SearchResult res = e.search(q, k);
            String diff = BruteForceSearcher.diff(res, BruteForceSearcher.search(e.store(), q, k));
            int all = BruteForceSearcher.search(e.store(), q, Integer.MAX_VALUE).size();
            if (diff != null || all != res.totalMatches) { bad++; if (bad < 4) System.out.println("  '" + q + "' k=" + k + " -> " + diff + " total " + res.totalMatches + "/" + all); }
        }
        check(bad == 0, label + " (" + queries + " random queries equal the brute-force oracle)");
    }

    static void randomVsOracle() {
        Random r = new Random(7);
        SearchEngine e = new SearchEngine();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            String id = "R" + i;
            ids.add(id);
            e.add(d(id, text(r, 4), text(r, 8), text(r, 40)));
        }
        compare(e, r, 600, "static collection");
        for (int i = 0; i < 600; i++) {
            int op = r.nextInt(3);
            if (op == 0) e.update(d(ids.get(r.nextInt(ids.size())), text(r, 4), text(r, 8), text(r, 40)));
            else if (op == 1) e.delete(ids.get(r.nextInt(ids.size())));
            else { String id = "N" + i; ids.add(id); e.add(d(id, text(r, 4), text(r, 8), text(r, 40))); }
        }
        compare(e, r, 600, "after 600 random add/update/delete");
    }
}
