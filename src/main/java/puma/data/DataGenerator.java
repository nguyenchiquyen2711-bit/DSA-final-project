package puma.data;

import java.io.*;
import java.util.Random;
import puma.model.Document;

/**
 * Synthetic Puma-style catalogue. Usage: DataGenerator <count> <out.jsonl> [seed]
 * Titles/descriptions use real-looking product vocabulary; bodies mix a Zipf-skewed base vocabulary with
 * pseudo-words so the dictionary reaches tens of thousands of terms (like a real corpus).
 */
public final class DataGenerator {
    static final String[] LINE = {"Suede Classic", "RS-X", "Future Rider", "Speedcat", "Palermo", "Deviate Nitro",
        "Velocity Nitro", "Ultraride", "Carina", "Clyde", "King Top", "Future 7", "Drift Cat", "Mayze", "Slipstream",
        "Caven", "Smash", "Cali", "Disc Blaze", "Scend Pro", "Rebound", "Anzarun", "Fast-R Nitro", "Orbita"};
    static final String[] CAT = {"sneakers", "running shoes", "football boots", "training shoes", "basketball shoes",
        "golf shoes", "t-shirt", "hoodie", "jacket", "shorts", "leggings", "backpack", "cap", "socks", "tracksuit"};
    static final String[] COLOR = {"black", "white", "red", "blue", "navy", "grey", "green", "pink", "yellow", "orange"};
    static final String[] FEAT = {"cushioned midsole", "breathable mesh upper", "suede upper", "recycled materials",
        "lightweight foam", "durable rubber outsole", "moisture wicking fabric", "padded collar", "retro styling",
        "responsive cushioning", "water resistant finish", "stretch fit"};
    static final String[] BASE = ("comfort style sport city street training run game match season collection design "
        + "classic modern urban light soft strong grip speed power balance support daily weekend travel gym fit "
        + "material fabric sole lace logo brand heritage limited edition release stock size color order delivery "
        + "return warranty care wash dry clean store customer review rating price sale offer").split(" ");
    static final String[] SYL = {"ka", "zo", "ri", "mu", "te", "lo", "va", "ne", "pi", "do", "xa", "qu", "ben", "tor", "lin", "sar"};

    /** The 60,000-word pseudo dictionary (consumes r first, as the file generator always did). */
    public static String[] pseudoWords(Random r) {
        String[] pseudo = new String[60000];
        for (int i = 0; i < pseudo.length; i++) {
            StringBuilder b = new StringBuilder();
            for (int k = 2 + r.nextInt(3); k > 0; k--) b.append(SYL[r.nextInt(SYL.length)]);
            pseudo[i] = b.toString();
        }
        return pseudo;
    }

    /** Document number i (1-based); draws from r in the same order as the file generator. Used in memory by puma.Bench. */
    public static Document make(int i, Random r, String[] pseudo) {
        String line = LINE[r.nextInt(LINE.length)], cat = CAT[r.nextInt(CAT.length)], col = COLOR[r.nextInt(COLOR.length)];
        String title = "Puma " + line + " " + col + " " + cat;
        String desc = "Men's " + cat + " with " + FEAT[r.nextInt(FEAT.length)] + " and " + FEAT[r.nextInt(FEAT.length)] + ".";
        StringBuilder body = new StringBuilder();
        for (int k = 40 + r.nextInt(80); k > 0; k--) {
            double u = r.nextDouble();
            body.append(r.nextDouble() < 0.7 ? BASE[(int) (BASE.length * u * u * u)] : pseudo[(int) (pseudo.length * Math.pow(u, 1.5))]);
            body.append(k % 12 == 0 ? ". " : " ");
        }
        return new Document(String.format("P%07d", i), title, desc, body.toString().trim());
    }

    public static void main(String[] a) throws IOException {
        int n = Integer.parseInt(a[0]);
        Random r = new Random(a.length > 2 ? Long.parseLong(a[2]) : 42);
        String[] pseudo = pseudoWords(r);
        try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(a[1]), "UTF-8"), 1 << 16)) {
            for (int i = 1; i <= n; i++) {
                Document d = make(i, r, pseudo);
                w.write("{\"id\":\"" + d.id + "\",\"title\":\"" + d.title + "\",\"description\":\"" + d.description.replace("\"", "\\\"")
                        + "\",\"content\":\"" + d.content + "\"}\n");
            }
        }
        System.out.println("wrote " + n + " documents to " + a[1]);
    }
}
