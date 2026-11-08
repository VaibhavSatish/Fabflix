package etl.schemas;

public class Movies {
    public String id;
    public String title;
    public int year;
    public String director;

    public void setId(String id) {
        this.id = id;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public boolean validSchema() {
        return this.id != null && !this.id.isEmpty() && this.title != null && !this.title.isEmpty();
    }

    @Override
    public String toString() {
        return String.format("ID: %s, Title: %s, Year: %d, Director: %s", this.id, this.title, this.year, this.director);
    }

    public void setYear(int year) {
        this.year = year;
    }

    public void setDirector(String director) {
        this.director = director;
    }
}
