package puma.search;

    public final String[] completed;
    public final String prefix;

    public ParsedQuery(String[] completed, String prefix) { this.completed = completed; this.prefix = prefix; }

    public boolean isEmpty() { return completed.length == 0 && prefix == null; }

    public boolean matches(String token) {
        for (String c : completed) if (c.equals(token)) return true;
        return prefix != null && token.startsWith(prefix);
    }
}
