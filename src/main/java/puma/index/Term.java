package puma.index;

/** A distinct word stored at a terminal trie node. Scratch fields are only used while (un)indexing. */
public final class Term {
    public final PostingList postings = new PostingList();
    public String word;
    int stamp;                    // scratch: which document pass last touched this term
    final int[] tf = new int[3];  // scratch: tf per field in the current document
}
