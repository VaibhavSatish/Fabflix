package etl.schemas;

public class Stars {
    public String id;
    public String name;
    public Integer birthYear;

    public void setId(String id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setBirthYear(Integer birthYear) {
        this.birthYear = birthYear;
    }

    public boolean validSchema() {
        return this.id != null && this.name != null;
    }

    @Override
    public String toString() {
        return String.format("ID: %s\nName: %s\nDOB: %d\n", this.id, this.name, this.birthYear);
    }

    public String getName() { return this.name; }
}
