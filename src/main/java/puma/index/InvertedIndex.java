package puma.index;

import puma.model.Document;
import puma.model.Fields;
import puma.text.Tokenizer;

/**
 * Inverted index over title, description and body. Each distinct term owns a PostingList
 * (docId -> packed per-field tf). Index/unindex of ONE document touches only its own terms,
 * so add/update/delete are incremental (no full rebuild).
 */
public final class InvertedIndex {
    public final Trie trie = new Trie();
    private int stampCounter;
    private Term[] distinct = new Term[64];
    private int distinctN;

    public void index(int docId, Document d) {
        collect(d, true);
        for (int i = 0; i < distinctN; i++) {
            Term t = distinct[i];
            t.postings.put(docId, Fields.pack(t.tf[0], t.tf[1], t.tf[2]));
        }
    }

    public void unindex(int docId, Document d) {
        collect(d, false);
        for (int i = 0; i < distinctN; i++) distinct[i].postings.remove(docId);
    }

    /** Fills `distinct` with the document's distinct terms and their per-field tf. */
    private void collect(Document d, boolean create) {
        final int stamp = ++stampCounter;
        distinctN = 0;
        for (int f = 0; f < 3; f++) {
            final int field = f;
            final String text = d.field(f);
            Tokenizer.scan(text, (tok, s, e) -> {
                Term t = create ? trie.getOrCreate(tok) : trie.find(tok);
                if (t == null) return;
                if (create && t.display == null) t.display = text.substring(s, e).toLowerCase(java.util.Locale.ROOT);
                if (t.stamp != stamp) {
                    t.stamp = stamp; t.tf[0] = t.tf[1] = t.tf[2] = 0;
                    if (distinctN == distinct.length) {
                        Term[] b = new Term[distinctN * 2];
                        System.arraycopy(distinct, 0, b, 0, distinctN);
                        distinct = b;
                    }
                    distinct[distinctN++] = t;
                }
                t.tf[field]++;
            });
        }
    }
}
