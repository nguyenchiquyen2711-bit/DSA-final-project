package puma;

import java.util.*;
import puma.data.DataGenerator;
import puma.model.Document;
import puma.search.*;

/**
 * Scale benchmark. Builds a SearchEngine over N synthetic documents and measures: build time, index size, query
 * latency (p50/p95/p99 over a mixed query set), the speed-up over the sequential-scan oracle with an equality check,
 * and the cost of incremental add/update/delete (the index is compared with the oracle again afterwards).
 * CLI: java -Xmx4g -cp out puma.Bench 10000 100000 [1000000]. Also served by the DSA Lab (/api/lab/scale).
 */
public final class Bench {
    public static final class Row { public String q; public int matches; public double indexAvg, scan; public boolean same; }

    public int docs, terms, samples, ops;
    public double buildMs, indexMb, heapMb, p50, p95, p99, suggestP50, suggestP95, addMs, updateMs, deleteMs;
    public boolean allSame, sameAfterUpdates;
    public final List<Row> rows = new ArrayList<>();

    private static final String[] QUERIES = {"sne", "sneakers ", "speedcat ", "puma speedcat ", "running shoes ", "black hoodie ",
        "football boots bl", "comfort style ", "zzzz ", "RARE "};
    private static final String[] PREFIXES = {"sp", "ru", "bl", "fo", "co"};

    private static double pct(double[] sorted, double p) { return sorted[Math.min(sorted.length - 1, (int) Math.ceil(sorted.length * p) - 1)]; }
    private static String f(double v) { return String.format(Locale.ROOT, "%.4f", v); }

    public static Bench run(int n) {
        Bench b = new Bench();
        b.docs = n;
        Random r = new Random(42);
        String[] pseudo = DataGenerator.pseudoWords(r);
        Document[] all = new Document[n];
        for (int i = 0; i < n; i++) all[i] = DataGenerator.make(i + 1, r, pseudo);

        SearchEngine e = new SearchEngine();
        long t0 = System.nanoTime();
        for (Document d : all) e.add(d);
        b.buildMs = (System.nanoTime() - t0) / 1e6;
        long[] st = e.stats();
        b.terms = (int) st[1];
        b.indexMb = st[4] / 1048576.0;
        System.gc();
        Runtime rt = Runtime.getRuntime();
        b.heapMb = (rt.totalMemory() - rt.freeMemory()) / 1048576.0;

        String[] qs = QUERIES.clone();
        String body = all[n / 2].content;
        qs[qs.length - 1] = body.substring(body.lastIndexOf(' ') + 1).replaceAll("[^\\p{L}\\p{N}]", "") + " ";

        // latency: every query 30 times after a warm-up, timed from the outside
        int reps = 30;
        double[] lat = new double[qs.length * reps], sum = new double[qs.length];
        for (String q : qs) for (int w = 0; w < 3; w++) e.search(q, 10);
        int k = 0;
        for (int rep = 0; rep < reps; rep++)
            for (int i = 0; i < qs.length; i++) {
                long a = System.nanoTime();
                e.search(qs[i], 10);
                lat[k] = (System.nanoTime() - a) / 1e6;
                sum[i] += lat[k++];
            }
        Arrays.sort(lat);
        b.samples = lat.length; b.p50 = pct(lat, .50); b.p95 = pct(lat, .95); b.p99 = pct(lat, .99);

        double[] sg = new double[PREFIXES.length * 40];
        k = 0;
        for (int rep = 0; rep < 40; rep++)
            for (String p : PREFIXES) { long a = System.nanoTime(); e.suggest(p, 6); sg[k++] = (System.nanoTime() - a) / 1e6; }
        Arrays.sort(sg);
        b.suggestP50 = pct(sg, .50); b.suggestP95 = pct(sg, .95);

        // correctness and speed-up against the sequential scan
        b.allSame = true;
        for (int i = 0; i < qs.length; i++) {
            Row row = new Row();
            row.q = qs[i];
            SearchResult res = e.search(qs[i], 10);
            long a = System.nanoTime();
            var oracle = BruteForceSearcher.search(e.store(), qs[i], 10);
            row.scan = (System.nanoTime() - a) / 1e6;
            row.same = BruteForceSearcher.diff(res, oracle) == null;
            row.matches = res.totalMatches;
            row.indexAvg = sum[i] / reps;
            b.allSame &= row.same;
            b.rows.add(row);
        }

        // incremental updates: update, delete, add `ops` documents each, timed one by one
        b.ops = Math.min(200, Math.max(20, n / 50));
        int ops = b.ops;
        Random m = new Random(7);
        int[] pick = new int[n];
        for (int i = 0; i < n; i++) pick[i] = i;
        for (int i = 0; i < 2 * ops; i++) { int j = i + m.nextInt(n - i); int t = pick[i]; pick[i] = pick[j]; pick[j] = t; }
        long tu = 0, td = 0, ta = 0;
        for (int i = 0; i < ops; i++) {
            Document old = all[pick[ops + i]];
            Document nd = new Document(old.id, old.title + " updated", old.description, DataGenerator.make(n + 1 + i, m, pseudo).content);
            long a = System.nanoTime(); e.update(nd); tu += System.nanoTime() - a;
        }
        for (int i = 0; i < ops; i++) { long a = System.nanoTime(); e.delete(all[pick[i]].id); td += System.nanoTime() - a; }
        for (int i = 0; i < ops; i++) {
            Document nd = DataGenerator.make(n + 1 + i, m, pseudo);
            long a = System.nanoTime(); e.add(nd); ta += System.nanoTime() - a;
        }
        b.updateMs = tu / 1e6 / ops; b.deleteMs = td / 1e6 / ops; b.addMs = ta / 1e6 / ops;
        b.sameAfterUpdates = true;
        for (int i : new int[]{1, 2, 4, 9}) b.sameAfterUpdates &= BruteForceSearcher.diff(e.search(qs[i], 10), BruteForceSearcher.search(e.store(), qs[i], 10)) == null;
        return b;
    }

    public double avgScan() { double s = 0; for (Row x : rows) s += x.scan; return s / rows.size(); }
    public double avgIndex() { double s = 0; for (Row x : rows) s += x.indexAvg; return s / rows.size(); }

    public String toJson() {
        StringBuilder s = new StringBuilder("{\"docs\":").append(docs).append(",\"terms\":").append(terms).append(",\"buildMs\":").append(f(buildMs))
            .append(",\"docsPerSec\":").append(f(docs / (buildMs / 1000))).append(",\"indexMb\":").append(f(indexMb)).append(",\"heapMb\":").append(f(heapMb))
            .append(",\"samples\":").append(samples).append(",\"p50\":").append(f(p50)).append(",\"p95\":").append(f(p95)).append(",\"p99\":").append(f(p99))
            .append(",\"suggestP50\":").append(f(suggestP50)).append(",\"suggestP95\":").append(f(suggestP95)).append(",\"ops\":").append(ops)
            .append(",\"addMs\":").append(f(addMs)).append(",\"updateMs\":").append(f(updateMs)).append(",\"deleteMs\":").append(f(deleteMs))
            .append(",\"allSame\":").append(allSame).append(",\"sameAfterUpdates\":").append(sameAfterUpdates).append(",\"queries\":[");
        for (int i = 0; i < rows.size(); i++) {
            Row x = rows.get(i);
            if (i > 0) s.append(',');
            s.append("{\"q\":\"").append(x.q).append("\",\"matches\":").append(x.matches).append(",\"indexAvg\":").append(f(x.indexAvg))
             .append(",\"scan\":").append(f(x.scan)).append(",\"same\":").append(x.same).append('}');
        }
        return s.append("]}").toString();
    }

    public static void main(String[] a) {
        System.out.println("| docs | build (s) | docs/s | index (MB) | terms | p50 (ms) | p95 (ms) | p99 (ms) | scan avg (ms) | speed-up | add / update / delete (ms) | matches oracle |");
        System.out.println("|---|---|---|---|---|---|---|---|---|---|---|---|");
        for (String s : a) {
            Bench b = run(Integer.parseInt(s));
            System.out.printf(Locale.ROOT, "| %,d | %.2f | %,.0f | %.1f | %,d | %.3f | %.3f | %.3f | %.1f | x%.0f | %.3f / %.3f / %.3f | %s |%n", b.docs, b.buildMs / 1000,
                b.docs / (b.buildMs / 1000), b.indexMb, b.terms, b.p50, b.p95, b.p99, b.avgScan(), b.avgScan() / Math.max(b.avgIndex(), 1e-9),
                b.addMs, b.updateMs, b.deleteMs, b.allSame && b.sameAfterUpdates ? "yes" : "NO");
        }
    }
}
