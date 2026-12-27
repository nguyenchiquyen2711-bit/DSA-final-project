package puma.model;

/** The three indexed fields, their relevance weights and the bit masks used for "matched field(s)". */
public final class Fields {
    public static final int TITLE = 0, DESC = 1, BODY = 2;
    public static final int[] WEIGHT = {5, 3, 1};
    public static final String[] NAME = {"title", "description", "body"};
    public static final int TF_CAP = 255;

    private Fields() {}

    /** Per (term, field) term frequency packed into one int, each capped at TF_CAP. */
    public static int pack(int tfTitle, int tfDesc, int tfBody) {
        return (Math.min(tfTitle, TF_CAP) << 16) | (Math.min(tfDesc, TF_CAP) << 8) | Math.min(tfBody, TF_CAP);
    }
    public static int tf(int packed, int field) { return (packed >>> (16 - 8 * field)) & 0xFF; }
    public static int score(int packed) {
        return WEIGHT[0] * tf(packed, 0) + WEIGHT[1] * tf(packed, 1) + WEIGHT[2] * tf(packed, 2);
    }
    public static int mask(int packed) {
        return (tf(packed, 0) > 0 ? 1 : 0) | (tf(packed, 1) > 0 ? 2 : 0) | (tf(packed, 2) > 0 ? 4 : 0);
    }
}
