package puma.data;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import puma.model.Document;
import puma.search.SearchEngine;

/** Imports JSONL (one object per line) or CSV (header: id,title,description,content; RFC-4180 quotes). */
public final class DataLoader {
    private DataLoader() {}

    public static final class Report { public int added, skipped; }

    public static Report load(Reader in, String format, SearchEngine engine) throws IOException {
        Report rep = new Report();
        BufferedReader br = new BufferedReader(in, 1 << 16);
        if ("csv".equalsIgnoreCase(format)) loadCsv(br, engine, rep);
        else loadJsonl(br, engine, rep);
        return rep;
    }

    public static Report loadFile(File f, SearchEngine engine) throws IOException {
        String fmt = f.getName().toLowerCase().endsWith(".csv") ? "csv" : "jsonl";
        try (Reader r = new InputStreamReader(new FileInputStream(f), "UTF-8")) { return load(r, fmt, engine); }
    }

    private static void accept(Document d, SearchEngine e, Report rep) {
        if (e.add(d)) rep.added++; else rep.skipped++;   // empty or duplicate id -> skipped
    }

        private static void loadJsonl(BufferedReader br, SearchEngine e, Report rep) throws IOException {
            for (String line; (line = br.readLine()) != null; ) {
                if (line.trim().isEmpty()) continue;

                Map<String, String> m = JsonLite.parseObject(line);

                if (m == null) {
                    rep.skipped++;
                    continue;
                }

                Document document = new Document(
                    m.get("id"),
                    m.get("title"),
                    m.get("description"),
                    m.get("content"),

                    m.get("product_id"),
                    m.get("sku"),
                    m.get("sku_type"),

                    m.get("brand"),
                    m.get("market"),

                    m.get("name"),
                    m.get("category"),
                    m.get("subcategory"),
                    m.get("gender"),
                    m.get("collection"),
                    m.get("color"),

                    parseLong(m.get("price")),
                    parseLong(m.get("original_price")),
                    m.get("currency"),

                    m.get("listing_status"),
                    m.get("availability"),

                    m.get("image_url"),
                    m.get("product_url"),
                    m.get("source_url"),
                    m.get("last_checked")
                );

                accept(document, e, rep);
            }
        }


        private static long parseLong(String value) {
            if (value == null || value.trim().isEmpty()) {
                return -1L;
            }

            try {
                return Long.parseLong(value.trim());
            } catch (NumberFormatException ex) {
                return -1L;
            }
        }


    private static void loadCsv(BufferedReader br, SearchEngine e, Report rep) throws IOException {
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false, header = true;
        int idCol = 0, tCol = 1, dCol = 2, cCol = 3;
        for (int c; (c = br.read()) >= 0; ) {
            char ch = (char) c;
            if (quoted) {
                if (ch == '"') { br.mark(1); int nx = br.read(); if (nx == '"') cell.append('"'); else { quoted = false; if (nx >= 0) br.reset(); } }
                else cell.append(ch);
            } else if (ch == '"') quoted = true;
            else if (ch == ',') { row.add(cell.toString()); cell.setLength(0); }
            else if (ch == '\n' || ch == '\r') {
                if (ch == '\r') { br.mark(1); if (br.read() != '\n') br.reset(); }
                row.add(cell.toString()); cell.setLength(0);
                if (header) {
                    for (int i = 0; i < row.size(); i++) {
                        String h = row.get(i).trim().toLowerCase();
                        if (h.equals("id")) idCol = i; else if (h.equals("title")) tCol = i;
                        else if (h.equals("description")) dCol = i; else if (h.equals("content")) cCol = i;
                    }
                    header = false;
                } else if (!(row.size() == 1 && row.get(0).isEmpty())) addRow(row, idCol, tCol, dCol, cCol, e, rep);
                row.clear();
            } else cell.append(ch);
        }
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString()); if (!header) addRow(row, idCol, tCol, dCol, cCol, e, rep); }
    }

    private static void addRow(List<String> r, int i, int t, int d, int c, SearchEngine e, Report rep) {
        accept(new Document(get(r, i), get(r, t), get(r, d), get(r, c)), e, rep);
    }
    private static String get(List<String> r, int i) { return i < r.size() ? r.get(i) : ""; }
}
