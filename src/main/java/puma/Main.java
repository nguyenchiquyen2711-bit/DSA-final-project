package puma;

import java.io.File;
import puma.data.DataLoader;
import puma.model.Document;
import puma.search.SearchEngine;
import puma.web.Server;

/** Usage: java -cp out puma.Main [data.jsonl|data.csv] [port]   (defaults: tiny sample, port 8080) */
public final class Main {
    public static void main(String[] args) throws Exception {
        int port = 8080;
        String data = null;
        for (String a : args) { if (a.matches("\\d{2,5}")) port = Integer.parseInt(a); else data = a; }

        SearchEngine engine = new SearchEngine();
        if (data != null) {
            long t0 = System.nanoTime();
            DataLoader.Report r = DataLoader.loadFile(new File(data), engine);
            System.out.printf("loaded %d docs (%d skipped) in %.0f ms%n", r.added, r.skipped, (System.nanoTime() - t0) / 1e6);
        } else {
            engine.add(new Document("S1", "Puma Suede Classic", "Iconic suede sneaker.", "A binary tree of colours and a classic sole."));
            engine.add(new Document("S2", "Puma RS-X Running Shoe", "Chunky retro runner.", "Binary search on sorted sizes helps stock lookups."));
            engine.add(new Document("S3", "Puma Training Hoodie", "Search for comfort.", "Soft fabric for the gym and the street."));
        }
        new Server(engine, new File("web")).start(port);
    }
}
