package mysql2mongodb;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Indexes;
import org.bson.Document;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Migrates movies, ratings, genres_in_movies/genres and stars_in_movies/stars
 * into the "movies" collection.
 *
 * <pre>
 * {
 *   _id: "tt0000001", title: "Carmencita", year: 1894, director: "...",
 *   rating: 8.4,                       // null when no rating row exists
 *   genres: ["Documentary", "Short"],
 *   stars: [ { id: "nm0000001", name: "Fred Astaire", birthYear: 1899 }, ... ]
 * }
 * </pre>
 */
public final class MigrateMovies {

    private MigrateMovies() {}

    public static final String COLLECTION_NAME = "movies";

    // Separators used to pack each star into one string inside GROUP_CONCAT.
    // A star is "id|:|name|:|birthYear" and stars are joined with "|~|".
    // Packing the three fields together keeps them aligned even when
    // birth_year is NULL (GROUP_CONCAT skips NULLs, which would shift a
    // separate birth-year list out of line with the ids and names).
    private static final String STAR_SEP  = "|~|";
    private static final String FIELD_SEP = "|:|";

    // -------------------------------------------------------------------------
    // migrateMovies
    // -------------------------------------------------------------------------
    public static int migrateMovies(Connection conn, MongoDatabase db) throws SQLException {
        MongoCollection<Document> collection = db.getCollection(COLLECTION_NAME);
        collection.drop(); // keeps the migration idempotent

        // The default group_concat_max_len (1024 bytes) silently truncates long star lists.
        try (Statement st = conn.createStatement()) {
            st.execute("SET SESSION group_concat_max_len = 10000000");
        }

        String sql = """
            SELECT
                m.id,
                m.title,
                m.year,
                m.director,
                r.rating,
                GROUP_CONCAT(DISTINCT g.name ORDER BY g.name SEPARATOR ',') AS genres,
                GROUP_CONCAT(DISTINCT CONCAT(s.id, '|:|', s.name, '|:|', IFNULL(s.birth_year, ''))
                             ORDER BY sc.movie_count DESC, s.name ASC, s.id ASC
                             SEPARATOR '|~|') AS stars_packed
            FROM movies m
            LEFT JOIN ratings r            ON r.movie_id   = m.id
            LEFT JOIN genres_in_movies gim ON gim.movie_id = m.id
            LEFT JOIN genres g             ON g.id         = gim.genre_id
            LEFT JOIN stars_in_movies  sim ON sim.movie_id = m.id
            LEFT JOIN stars s              ON s.id         = sim.star_id
            LEFT JOIN (
                SELECT star_id, COUNT(*) AS movie_count
                FROM stars_in_movies
                GROUP BY star_id
            ) sc ON sc.star_id = s.id
            GROUP BY m.id, m.title, m.year, m.director, r.rating
            ORDER BY m.id
            """;

        int total = 0;
        List<Document> batch = new ArrayList<>(MigrationUtils.BATCH_SIZE);

        try (PreparedStatement ps = conn.prepareStatement(sql,
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            ps.setFetchSize(Integer.MIN_VALUE); // stream rows instead of loading them all

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    batch.add(buildMovieDocument(rs));
                    if (batch.size() >= MigrationUtils.BATCH_SIZE) {
                        total += MigrationUtils.insertBatch(collection, batch);
                        System.out.printf("  Inserted %d movies so far...%n", total);
                    }
                }
            }
        }
        total += MigrationUtils.insertBatch(collection, batch);
        return total;
    }

    // -------------------------------------------------------------------------
    // buildMovieDocument
    // -------------------------------------------------------------------------
    public static Document buildMovieDocument(ResultSet rs) throws SQLException {
        Document doc = new Document();

        doc.append("_id",      rs.getString("id"));
        doc.append("title",    rs.getString("title"));
        doc.append("year",     rs.getInt("year"));
        doc.append("director", rs.getString("director"));

        double rating = rs.getDouble("rating");
        doc.append("rating", rs.wasNull() ? null : rating);

        doc.append("genres", MigrationUtils.splitCsv(rs.getString("genres")));
        doc.append("stars",  parseStars(rs.getString("stars_packed")));

        return doc;
    }

    private static List<Document> parseStars(String packed) {
        List<Document> stars = new ArrayList<>();
        if (packed == null || packed.isEmpty()) return stars;

        for (String record : packed.split(Pattern.quote(STAR_SEP))) {
            String[] f = record.split(Pattern.quote(FIELD_SEP), -1); // -1 keeps trailing empty field
            if (f.length < 2) continue;

            Integer birthYear = null;
            if (f.length >= 3 && !f[2].trim().isEmpty()) {
                try { birthYear = Integer.parseInt(f[2].trim()); }
                catch (NumberFormatException ignored) {}
            }
            stars.add(new Document("id", f[0])
                    .append("name", f[1])
                    .append("birthYear", birthYear));
        }
        return stars;
    }

    // -------------------------------------------------------------------------
    // createMovieIndex
    // -------------------------------------------------------------------------
    public static void createMovieIndex(MongoCollection<Document> collection) {
        collection.createIndex(Indexes.text("title"));
        collection.createIndex(Indexes.ascending("year"));
        collection.createIndex(Indexes.ascending("director"));
        collection.createIndex(Indexes.descending("rating"));
        collection.createIndex(Indexes.ascending("genres"));
        collection.createIndex(Indexes.ascending("stars.id"));
        System.out.println("    text(title), year, director, rating desc, genres, stars.id");
    }
}