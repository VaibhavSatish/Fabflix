package etl.schemas;

public class StarsInMovies {
    public String starId;
    public String movieId;
    public String starName;
    public String movieTitle;

    public StarsInMovies() {}

    public StarsInMovies(String starId, String movieId) {
        this.starId = starId;
        this.movieId = movieId;
    }

    public StarsInMovies(String starId, String movieId, String starName, String movieTitle) {
        this.starId = starId;
        this.movieId = movieId;
        this.starName = starName;
        this.movieTitle = movieTitle;
    }

    public String getStarId() {
        return starId;
    }

    public void setStarId(String starId) {
        this.starId = starId;
    }

    public String getMovieId() {
        return movieId;
    }

    public void setMovieId(String movieId) {
        this.movieId = movieId;
    }

    public String getStarName() {
        return starName;
    }

    public void setStarName(String starName) {
        this.starName = starName;
    }

    public String getMovieTitle() {
        return movieTitle;
    }

    public void setMovieTitle(String movieTitle) {
        this.movieTitle = movieTitle;
    }

    public boolean validSchema() {
        return this.starId != null && !this.starId.isEmpty()
                && this.movieId != null && !this.movieId.isEmpty();
    }

    @Override
    public String toString() {
        return String.format("Star ID: %s, Movie ID: %s", this.starId, this.movieId);
    }
}
