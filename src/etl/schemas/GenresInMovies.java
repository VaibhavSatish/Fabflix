package etl.schemas;

public class GenresInMovies {
    public String genreId;
    public String movieId;

    public GenresInMovies() {}

    public GenresInMovies(String genreId, String movieId) {
        this.genreId = genreId;
        this.movieId = movieId;
    }

    public String getGenreId() {
        return genreId;
    }

    public void setGenreId(String genreId) {
        this.genreId = genreId;
    }

    public String getMovieId() {
        return movieId;
    }

    public void setMovieId(String movieId) {
        this.movieId = movieId;
    }

    public boolean validSchema() {
        return this.genreId != null && !this.genreId.isEmpty()
                && this.movieId != null && !this.movieId.isEmpty();
    }

    @Override
    public String toString() {
        return String.format("Genre ID: %s, Movie ID: %s", this.genreId, this.movieId);
    }
}
