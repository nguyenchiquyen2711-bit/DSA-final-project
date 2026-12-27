package puma;

import java.io.File;
import java.nio.file.Path;
import puma.data.DataLoader;
import puma.search.SearchEngine;
import puma.web.Server;
import puma.shop.ProductDataStore;

/**
 * Usage:
 *   java -cp out puma.Main [port]
 *   java -cp out puma.Main --products data/puma_products.jsonl [port]
 *   java -cp out puma.Main --docs data/search_docs.jsonl [port]
 *
 * The shop catalogue defaults to data/puma_products.jsonl. It is generated from
 * Seed exactly once when missing, then loaded from disk on every later run.
 */
public final class Main {
    public static void main(String[] args) throws Exception {
        int port = 8080;
        Path productsPath = Path.of("data", "puma_products.jsonl");
        String docsData = null;
        String adminPassword = System.getenv("PUMA_ADMIN_PASSWORD");

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if ("--products".equals(a) && i + 1 < args.length) {
                productsPath = Path.of(args[++i]);
            } else if ("--docs".equals(a) && i + 1 < args.length) {
                docsData = args[++i];
            } else if ("--admin-password".equals(a) && i + 1 < args.length) {
                adminPassword = args[++i];
            } else if (a.matches("\\d{2,5}")) {
                port = Integer.parseInt(a);
            } else if (a.startsWith("--products=")) {
                productsPath = Path.of(a.substring("--products=".length()));
            } else if (a.startsWith("--docs=")) {
                docsData = a.substring("--docs=".length());
            } else if (a.endsWith(".csv") || a.endsWith(".jsonl")) {
                // Preserve the previous positional argument for the full-text document corpus.
                docsData = a;
            }
        }

        SearchEngine engine = new SearchEngine();
        var products = ProductDataStore.loadOrCreate(productsPath, 1500, 2026);
        puma.shop.ShopService shop = new puma.shop.ShopService(engine, products);
        System.out.println("shop: " + shop.catalog.size() + " fixed products, "
                + shop.stores().length + " sample stores");
        System.out.println("product data: " + productsPath.toAbsolutePath());

        boolean generated = adminPassword == null || adminPassword.isEmpty();
        if (generated) { byte[] r = new byte[6]; new java.security.SecureRandom().nextBytes(r); adminPassword = java.util.HexFormat.of().formatHex(r); }
        puma.shop.Accounts accounts = new puma.shop.Accounts(adminPassword);
        puma.shop.Reviews reviews = new puma.shop.Reviews();
        shop.persistTo(Path.of("data", "state", "shop-state.txt"), accounts, reviews);
        System.out.println("admin account: email 'admin', password '" + adminPassword + "'"
                + (generated ? " (random for this run; set --admin-password or PUMA_ADMIN_PASSWORD to keep it fixed)" : ""));

        if (docsData != null) {
            long t0 = System.nanoTime();
            DataLoader.Report r = DataLoader.loadFile(new File(docsData), engine);
            System.out.printf("loaded %d extra search docs (%d skipped) in %.0f ms%n",
                    r.added, r.skipped, (System.nanoTime() - t0) / 1e6);
        }
        new Server(engine, new File("web"), shop).auth(accounts, reviews).start(port);
    }
}
