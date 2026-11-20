package puma.model;

/** Immutable document: id, title, description, content (body). Missing fields become "". */
public final class Document {
    public final String id, title, description, content;

    public Document(String id, String title, String description, String content) {
        this.id = id == null ? "" : id;
        this.title = title == null ? "" : title;
        this.description = description == null ? "" : description;
        this.content = content == null ? "" : content;
    }

    public String field(int f) { return f == 0 ? title : f == 1 ? description : content; }
}
