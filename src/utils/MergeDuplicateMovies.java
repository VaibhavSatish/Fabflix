package utils;

import java.sql.*;
import java.util.*;

/**
 * Scans all movies across ALL years in MySQL and merges duplicates with the same title.
 * Mirrors the MongoDB MergeDuplicateMovies script for the MySQL schema.
 */
public class MergeDuplicateMovies {

    private static class MovieRecord {
        String id;
        String title;
        int year;
        String director;
        Float rating;
        Integer voteCount;
        int genreCount;
        int starCount;

        MovieRecord(String id, String title, int year, String director,
                    Float rating, Integer voteCount, int genreCount, int starCount) {
            this.id = id;
            this.title = title;
            this.year = year;
            this.director = director;
            this.rating = rating;
            this.voteCount = voteCount;
            this.genreCount = genreCount;
            this.starCount = starCount;
        }
    }

    private static String getEnv(String key, String defaultValue) {
        String val = System.getenv(key);
        return (val != null && !val.trim().isEmpty()) ? val : defaultValue;
    }

    public static void main(String[] args) {
        String dbUrl = getEnv("FABFLIX_DB_URL", "jdbc:mysql://localhost:3306/moviedb?autoReconnect=true&useSSL=false&allowPublicKeyRetrieval=true");
        String dbUser = getEnv("FABFLIX_DB_USER", "mytestuser");
        String dbPassword = getEnv("FABFLIX_DB_PASSWORD", "My6$Password");

        System.out.println("Connecting to MySQL: " + dbUrl + " (User: " + dbUser + ")");

        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            System.err.println("Warning: MySQL JDBC Driver class not found: " + e.getMessage());
        }

        try (Connection conn = DriverManager.getConnection(dbUrl, dbUser, dbPassword)) {
            conn.setAutoCommit(false);

            // 1. Count total movies before merge
            long totalMoviesBefore = 0;
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM movies")) {
                if (rs.next()) {
                    totalMoviesBefore = rs.getLong(1);
                }
            }
            System.out.println("Total movies in database before merge: " + totalMoviesBefore);

            // 2. Load all movies with rating, genre_count, star_count
            System.out.println("Loading movies and metadata from MySQL...");
            String query = """
                SELECT m.id, m.title, m.year, m.director, r.rating, r.vote_count,
                       (SELECT COUNT(*) FROM genres_in_movies gim WHERE gim.movie_id = m.id) AS genre_count,
                       (SELECT COUNT(*) FROM stars_in_movies sim WHERE sim.movie_id = m.id) AS star_count
                FROM movies m
                LEFT JOIN ratings r ON r.movie_id = m.id
                ORDER BY m.id
                """;

            Map<String, List<MovieRecord>> titleMap = new LinkedHashMap<>();
            try (PreparedStatement ps = conn.prepareStatement(query);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString("id");
                    String title = rs.getString("title");
                    int year = rs.getInt("year");
                    String director = rs.getString("director");
                    float rVal = rs.getFloat("rating");
                    Float rating = rs.wasNull() ? null : rVal;
                    int vVal = rs.getInt("vote_count");
                    Integer voteCount = rs.wasNull() ? null : vVal;
                    int genreCount = rs.getInt("genre_count");
                    int starCount = rs.getInt("star_count");

                    if (title == null || title.trim().isEmpty()) continue;
                    String norm = title.trim().toLowerCase();
                    titleMap.computeIfAbsent(norm, k -> new ArrayList<>())
                            .add(new MovieRecord(id, title, year, director, rating, voteCount, genreCount, starCount));
                }
            }

            int mergedGroupCount = 0;
            int deletedMovieCount = 0;

            // Prepared statements for merging foreign key records and duplicate rows
            String sqlInsertStars = "INSERT IGNORE INTO stars_in_movies (star_id, movie_id) SELECT star_id, ? FROM stars_in_movies WHERE movie_id = ?";
            String sqlDeleteStars = "DELETE FROM stars_in_movies WHERE movie_id = ?";
            String sqlInsertGenres = "INSERT IGNORE INTO genres_in_movies (genre_id, movie_id) SELECT genre_id, ? FROM genres_in_movies WHERE movie_id = ?";
            String sqlDeleteGenres = "DELETE FROM genres_in_movies WHERE movie_id = ?";
            String sqlUpdateSales = "UPDATE sales SET movie_id = ? WHERE movie_id = ?";
            String sqlUpdateRating = "UPDATE ratings SET movie_id = ? WHERE movie_id = ?";
            String sqlDeleteRating = "DELETE FROM ratings WHERE movie_id = ?";
            String sqlDeleteMovie = "DELETE FROM movies WHERE id = ?";
            String sqlUpdateMovie = "UPDATE movies SET director = ?, year = ? WHERE id = ?";

            try (PreparedStatement psInsertStars = conn.prepareStatement(sqlInsertStars);
                 PreparedStatement psDeleteStars = conn.prepareStatement(sqlDeleteStars);
                 PreparedStatement psInsertGenres = conn.prepareStatement(sqlInsertGenres);
                 PreparedStatement psDeleteGenres = conn.prepareStatement(sqlDeleteGenres);
                 PreparedStatement psUpdateSales = conn.prepareStatement(sqlUpdateSales);
                 PreparedStatement psUpdateRating = conn.prepareStatement(sqlUpdateRating);
                 PreparedStatement psDeleteRating = conn.prepareStatement(sqlDeleteRating);
                 PreparedStatement psDeleteMovie = conn.prepareStatement(sqlDeleteMovie);
                 PreparedStatement psUpdateMovie = conn.prepareStatement(sqlUpdateMovie)) {

                for (Map.Entry<String, List<MovieRecord>> entry : titleMap.entrySet()) {
                    List<MovieRecord> docs = entry.getValue();
                    if (docs.size() <= 1) continue;

                    // Pick the best authoritative document:
                    // 1. Prefers having a non-null rating (+100)
                    // 2. Prefers year != 2000 (+50, else +10)
                    // 3. Prefers director != "Unknown" and non-empty (+30)
                    // 4. Prefers having genres (+20)
                    // 5. Prefers having stars (+10)
                    MovieRecord bestDoc = docs.get(0);
                    for (int i = 1; i < docs.size(); i++) {
                        MovieRecord cand = docs.get(i);
                        if (scoreDoc(cand) > scoreDoc(bestDoc)) {
                            bestDoc = cand;
                        }
                    }

                    String bestId = bestDoc.id;
                    String bestTitle = bestDoc.title;
                    int bestYear = bestDoc.year;
                    String bestDirector = bestDoc.director;
                    Float bestRating = bestDoc.rating;

                    List<String> idsToDelete = new ArrayList<>();

                    for (MovieRecord other : docs) {
                        String otherId = other.id;
                        if (otherId.equals(bestId)) continue;

                        idsToDelete.add(otherId);

                        // If bestDoc had unknown director but other has known director, take it
                        if ((bestDirector == null || "unknown".equalsIgnoreCase(bestDirector.trim()))
                                && other.director != null
                                && !"unknown".equalsIgnoreCase(other.director.trim())) {
                            bestDirector = other.director;
                        }

                        // If bestDoc had no rating but other does, take it
                        if (bestRating == null && other.rating != null) {
                            bestRating = other.rating;
                        }

                        // If bestDoc had year 2000 but other has a specific year, take it
                        if (bestYear == 2000 && other.year != 2000 && other.year > 0) {
                            bestYear = other.year;
                        }
                    }

                    System.out.printf("Merging %d copies of '%s' (Winner ID: %s, Year: %d) -> Removing %s%n",
                            docs.size(), bestTitle, bestId, bestYear, idsToDelete);

                    // Re-link foreign keys and delete each duplicate
                    for (String delId : idsToDelete) {
                        // 1. Move stars
                        psInsertStars.setString(1, bestId);
                        psInsertStars.setString(2, delId);
                        psInsertStars.executeUpdate();

                        psDeleteStars.setString(1, delId);
                        psDeleteStars.executeUpdate();

                        // 2. Move genres
                        psInsertGenres.setString(1, bestId);
                        psInsertGenres.setString(2, delId);
                        psInsertGenres.executeUpdate();

                        psDeleteGenres.setString(1, delId);
                        psDeleteGenres.executeUpdate();

                        // 3. Move sales
                        psUpdateSales.setString(1, bestId);
                        psUpdateSales.setString(2, delId);
                        psUpdateSales.executeUpdate();

                        // 4. Handle rating
                        if (bestDoc.rating == null && bestRating != null) {
                            // bestDoc adopted other's rating
                            psUpdateRating.setString(1, bestId);
                            psUpdateRating.setString(2, delId);
                            psUpdateRating.executeUpdate();
                            bestDoc.rating = bestRating;
                        } else {
                            psDeleteRating.setString(1, delId);
                            psDeleteRating.executeUpdate();
                        }

                        // 5. Delete duplicate movie row
                        psDeleteMovie.setString(1, delId);
                        psDeleteMovie.executeUpdate();
                        deletedMovieCount++;
                    }

                    // Update winner movie row
                    psUpdateMovie.setString(1, bestDirector != null ? bestDirector : "");
                    psUpdateMovie.setInt(2, bestYear);
                    psUpdateMovie.setString(3, bestId);
                    psUpdateMovie.executeUpdate();

                    conn.commit();
                    mergedGroupCount++;
                }
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }

            // 3. Count total movies after merge
            long totalMoviesAfter = 0;
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM movies")) {
                if (rs.next()) {
                    totalMoviesAfter = rs.getLong(1);
                }
            }

            System.out.println("Merge complete!");
            System.out.println("Duplicate title groups merged: " + mergedGroupCount);
            System.out.println("Total duplicate documents removed: " + deletedMovieCount);
            System.out.println("Total movies in database after merge: " + totalMoviesAfter);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static int scoreDoc(MovieRecord doc) {
        int score = 0;
        if (doc.rating != null) score += 100;
        if (doc.year > 0) {
            if (doc.year != 2000) score += 50; // Real parsed year
            else score += 10;
        }
        if (doc.director != null && !doc.director.trim().isEmpty() && !"unknown".equalsIgnoreCase(doc.director.trim())) {
            score += 30;
        }
        if (doc.genreCount > 0) score += 20;
        if (doc.starCount > 0) score += 10;
        return score;
    }
}
