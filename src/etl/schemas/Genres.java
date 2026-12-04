package etl.schemas;

public class Genres {
    public String id;
    public String name;

    public Genres() {}

    public Genres(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean validSchema() {
        return this.id != null && !this.id.isEmpty() && this.name != null && !this.name.isEmpty();
    }

    @Override
    public String toString() {
        return String.format("ID: %s, Name: %s", this.id, this.name);
    }
}
