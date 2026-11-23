package mysql2mongodb;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Indexes;
import org.bson.Document;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Migrates stars and stars_in_movies into the "stars" collection, with every
 * movie a star has appeared in embedded on the star.
 *
 * <pre>
 * {
 *   _id: "nm0000001", name: "Fred Astaire", birthYear: 1899,   // birthYear is null when unknown
 *   movies: [ { id: "tt0000001", title: "Carmencita" }, ... ]  // newest first, empty if none
 * }
 * </pre>
 *
 * The star fields match the star objects already embedded in "movies"
 * ({ id, name, birthYear }), except that the star's id is stored as _id here.
 * Both directions (movies.stars and stars.movies) are built from the same
 * stars_in_movies rows, so they agree at migration time.
 */
public final class MigrateStars {

    private MigrateStars() {}

    public static final String COLLECTION_NAME = "stars";

    // -------------------------------------------------------------------------
    // migrateStars
    // -------------------------------------------------------------------------
    public static int migrateStars(Connection conn, MongoDatabase db) throws SQLException {
        MongoCollection<Document> collection = db.getCollection(COLLECTION_NAME);
        collection.drop(); // keeps the migration idempotent

        // One row per (star, movie) pair. LEFT JOINs keep stars that have no movies
        // (they come back as a single row with NULL movie columns). Rows are sorted by
        // star so all of a star's rows arrive together and can be grouped while streaming.
        String sql = """
            SELECT s.id, s.name, s.birth_year,
                   m.id    AS movie_id,
                   m.title AS movie_title
            FROM stars s
            LEFT JOIN stars_in_movies sim ON sim.star_id = s.id
            LEFT JOIN movies m            ON m.id        = sim.movie_id
            ORDER BY s.id, m.year DESC, m.title ASC, m.id ASC
            """;

        int total = 0;
        List<Document> batch = new ArrayList<>(MigrationUtils.BATCH_SIZE);

        String currentStarId = null;
        Document currentStar = null;
        List<Document> currentMovies = null;

        try (PreparedStatement ps = conn.prepareStatement(sql,
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            ps.setFetchSize(Integer.MIN_VALUE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String starId = rs.getString("id");

                    // A new star begins: the previous star is complete, so queue it.
                    if (!starId.equals(currentStarId)) {
                        if (currentStar != null) {
                            batch.add(currentStar);
                            if (batch.size() >= MigrationUtils.BATCH_SIZE) {
                                total += MigrationUtils.insertBatch(collection, batch);
                                System.out.printf("  Inserted %d stars so far...%n", total);
                            }
                        }
                        currentStarId = starId;
                        currentMovies = new ArrayList<>();
                        currentStar = buildStarDocument(rs, currentMovies);
                    }

                    // Add this row's movie (null for a star with no movies).
                    String movieId = rs.getString("movie_id");
                    if (movieId != null) {
                        currentMovies.add(new Document("id", movieId)
                                .append("title", rs.getString("movie_title")));
                    }
                }
            }
        }

        // Queue the final star, then flush what's left.
        if (currentStar != null) batch.add(currentStar);
        total += MigrationUtils.insertBatch(collection, batch);
        return total;
    }

    // -------------------------------------------------------------------------
    // buildStarDocument
    // -------------------------------------------------------------------------
    /**
     * Builds the star document from the star columns of the current row. The
     * {@code movies} list is kept by reference, so the caller can keep adding
     * movies to it while the remaining rows for this star are read.
     */
    public static Document buildStarDocument(ResultSet rs, List<Document> movies) throws SQLException {
        int birthYear = rs.getInt("birth_year");
        Integer birthYearOrNull = rs.wasNull() ? null : birthYear;

        return new Document("_id", rs.getString("id"))
                .append("name", rs.getString("name"))
                .append("birthYear", birthYearOrNull)
                .append("movies", movies);
    }

    // -------------------------------------------------------------------------
    // createStarIndex
    // -------------------------------------------------------------------------
    public static void createStarIndex(MongoCollection<Document> collection) {
        // _id (the star id) is already indexed.
        collection.createIndex(Indexes.ascending("name"));        // search and sort by name
        collection.createIndex(Indexes.ascending("movies.id"));   // find stars by movie id
        System.out.println("    name, movies.id");
    }
}