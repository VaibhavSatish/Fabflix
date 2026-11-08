package etl.schemas;

public class Movies {
    public String id;
    public String title;
    public int year;
    public String director;

    public Movies() {}

    public Movies(String id, String title, int year, String director) {
        this.id = id;
        this.title = title;
        this.year = year;
        this.director = director;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public String getDirector() {
        return director;
    }

    public void setDirector(String director) {
        this.director = director;
    }

    public boolean validSchema() {
        return this.id != null && !this.id.isEmpty() && this.title != null && !this.title.isEmpty();
    }

    @Override
    public String toString() {
        return String.format("ID: %s, Title: %s, Year: %d, Director: %s", this.id, this.title, this.year, this.director);
    }
}
