package puma.index;

import puma.ds.StringIntMap;
import puma.model.Document;

/** Dense internal ids (slots) -> documents, plus a hash map external id -> slot. Deleted slots become null. */
public final class DocStore {
    private Document[] docs = new Document[1024];
    private int slots, alive;
    private final StringIntMap byId = new StringIntMap();

    public int slots() { return slots; }
    public int alive() { return alive; }
    public Document get(int slot) { return docs[slot]; }
    public int lookup(String id) { return byId.get(id); }

    /** @return new slot, or -1 when the id is empty or already used. */
    public int add(Document d) {
        if (d.id.isEmpty() || byId.get(d.id) >= 0) return -1;
        if (slots == docs.length) {
            Document[] b = new Document[slots * 2];
            System.arraycopy(docs, 0, b, 0, slots);
            docs = b;
        }
        docs[slots] = d;
        byId.put(d.id, slots);
        alive++;
        return slots++;
    }

    public void replace(int slot, Document d) { docs[slot] = d; }

    public void remove(int slot) {
        byId.remove(docs[slot].id);
        docs[slot] = null;
        alive--;
    }

    public long textBytes() {
        long c = 0;
        for (int i = 0; i < slots; i++) {
            Document d = docs[i];
            if (d != null) c += d.id.length() + d.title.length() + d.description.length() + d.content.length();
        }
        return c;
    }
}
