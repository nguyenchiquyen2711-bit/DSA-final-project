package puma.search;

/** completed = words followed by a separator (exact, AND); prefix = the word still being typed (or null). */
public final class ParsedQuery {
    public final String[] completed;
    public final String prefix;

    public ParsedQuery(String[] completed, String prefix) { this.completed = completed; this.prefix = prefix; }

    public boolean isEmpty() { return completed.length == 0 && prefix == null; }

    /** Used by highlighting: does this document token correspond to a query term? */
    public boolean matches(String token) {
        for (String c : completed) if (c.equals(token)) return true;
        return prefix != null && token.startsWith(prefix);
    }
}
