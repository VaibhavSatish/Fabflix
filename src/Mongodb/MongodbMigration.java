package Mongodb;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import org.bson.Document;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Migrates the Fabflix MySQL database into MongoDB.
 *
 * <p>Document shape stored in the "movies" collection:
 * <pre>
 * {
 *   _id:      "tt0000001",          // movie.id
 *   title:    "Carmencita",
 *   year:     1894,
 *   director: "William K.L. Dickson",
 *   rating:   8.4,                  // null when no rating row exists
 *   genres:   ["Documentary", "Short"],
 *   stars: [
 *     { id: "nm0000001", name: "Fred Astaire", birthYear: 1899 },
 *     ...
 *   ]
 * }
 * </pre>
 *
 * <p>Connection details are read from environment variables:
 * <ul>
 *   <li>{@code FABFLIX_DB_URL}      – JDBC URL (default: jdbc:mysql://localhost:3306/moviedb)</li>
 *   <li>{@code FABFLIX_DB_USER}     – MySQL username</li>
 *   <li>{@code FABFLIX_DB_PASSWORD} – MySQL password</li>
 *   <li>{@code MONGODB_URI}         – MongoDB connection URI (default: mongodb://localhost:27017)</li>
 *   <li>{@code MONGODB_DB}          – MongoDB database name  (default: moviedb)</li>
 * </ul>
 */
public class MongodbMigration {

    // -------------------------------------------------------------------------
    // Configuration (read from environment, with sensible defaults)
    // -------------------------------------------------------------------------
    private static final String MYSQL_URL      = getEnv("FABFLIX_DB_URL", "jdbc:mysql://localhost:3306/moviedb");
    private static final String MYSQL_USER     = getEnv("FABFLIX_DB_USER", "");
    private static final String MYSQL_PASSWORD = getEnv("FABFLIX_DB_PASSWORD", "");
    private static final String MONGO_URI      = getEnv("MONGODB_URI", "mongodb://localhost:27017");
    private static final String MONGO_DB       = getEnv("MONGODB_DB", "moviedb");
    private static final String MONGO_COLLECTION = "movies";

    private static final int BATCH_SIZE = 500;

    // -------------------------------------------------------------------------
    // Entry point
    // -------------------------------------------------------------------------
    public static void main(String[] args) {
        MongodbMigration migrator = new MongodbMigration();
        try {
            migrator.run();
        } catch (Exception e) {
            System.err.println("Migration failed: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    // -------------------------------------------------------------------------
    // Core migration logic
    // -------------------------------------------------------------------------
    public void run() throws Exception {
        long totalStart = System.currentTimeMillis();

        System.out.println("=== Fabflix MongoDB Migration ===");
        System.out.printf("  MySQL:   %s%n", MYSQL_URL);
        System.out.printf("  MongoDB: %s / %s.%s%n%n", MONGO_URI, MONGO_DB, MONGO_COLLECTION);

        try (Connection mysqlConn = getMysqlConnection();
             MongoClient mongoClient = MongoClients.create(MONGO_URI)) {

            MongoDatabase mongoDatabase = mongoClient.getDatabase(MONGO_DB);
            MongoCollection<Document> collection = mongoDatabase.getCollection(MONGO_COLLECTION);

            // 1. Drop existing collection so the migration is idempotent
            System.out.println("Step 1: Dropping existing collection...");
            collection.drop();
            System.out.println("  Collection dropped (or did not exist).");

            // 2. Build and insert documents in batches
            System.out.println("Step 2: Migrating movies from MySQL → MongoDB...");
            int inserted = migrateMovies(mysqlConn, collection);
            System.out.printf("  %d movie documents inserted.%n%n", inserted);

            // 3. Create indexes for common query patterns
            System.out.println("Step 3: Creating indexes...");
            createIndexes(collection);
            System.out.println("  Indexes created.");
        }

        long elapsed = System.currentTimeMillis() - totalStart;
        System.out.printf("%nMigration complete in %d ms.%n", elapsed);
    }

    // -------------------------------------------------------------------------
    // Migration: fetch every movie plus its genres and stars, build documents
    // -------------------------------------------------------------------------
    private int migrateMovies(Connection conn, MongoCollection<Document> collection)
            throws SQLException {

        /*
         * Main query: one row per movie.
         *   - genres aggregated as a comma-separated string (sorted)
         *   - stars sub-select aggregates id/name/birthYear triples, sorted by
         *     descending movie-count (same ordering used by SingleMovieServlet)
         */
        String sql = """
            SELECT
                m.id,
                m.title,
                m.year,
                m.director,
                r.rating,
                GROUP_CONCAT(DISTINCT g.name   ORDER BY g.name        SEPARATOR ',') AS genres,
                GROUP_CONCAT(DISTINCT s.id     ORDER BY sc.movie_count DESC, s.name ASC SEPARATOR ',') AS star_ids,
                GROUP_CONCAT(DISTINCT s.name   ORDER BY sc.movie_count DESC, s.name ASC SEPARATOR ',') AS star_names,
                GROUP_CONCAT(DISTINCT s.birth_year
                                            ORDER BY sc.movie_count DESC, s.name ASC SEPARATOR ',') AS star_birth_years
            FROM movies m
            LEFT JOIN ratings r            ON r.movie_id  = m.id
            LEFT JOIN genres_in_movies gim ON gim.movie_id = m.id
            LEFT JOIN genres g             ON g.id         = gim.genre_id
            LEFT JOIN stars_in_movies  sim ON sim.movie_id  = m.id
            LEFT JOIN stars s              ON s.id          = sim.star_id
            LEFT JOIN (
                SELECT star_id, COUNT(*) AS movie_count
                FROM stars_in_movies
                GROUP BY star_id
            ) sc ON sc.star_id = s.id
            GROUP BY m.id, m.title, m.year, m.director, r.rating
            ORDER BY m.id
            """;

        int totalInserted = 0;
        List<Document> batch = new ArrayList<>(BATCH_SIZE);

        try (PreparedStatement ps = conn.prepareStatement(sql,
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            // Stream large result sets efficiently
            ps.setFetchSize(Integer.MIN_VALUE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Document doc = buildMovieDocument(rs);
                    batch.add(doc);

                    if (batch.size() >= BATCH_SIZE) {
                        collection.insertMany(batch);
                        totalInserted += batch.size();
                        System.out.printf("  Inserted %d documents so far...%n", totalInserted);
                        batch.clear();
                    }
                }
            }
        }

        // Flush remaining documents
        if (!batch.isEmpty()) {
            collection.insertMany(batch);
            totalInserted += batch.size();
        }

        return totalInserted;
    }

    // -------------------------------------------------------------------------
    // Build a single movie Document from the current ResultSet row
    // -------------------------------------------------------------------------
    private Document buildMovieDocument(ResultSet rs) throws SQLException {
        Document doc = new Document();

        // Core movie fields
        doc.append("_id",      rs.getString("id"));
        doc.append("title",    rs.getString("title"));
        doc.append("year",     rs.getInt("year"));
        doc.append("director", rs.getString("director"));

        // Rating (nullable)
        double rating = rs.getDouble("rating");
        doc.append("rating", rs.wasNull() ? null : rating);

        // Genres → List<String>
        doc.append("genres", splitCsv(rs.getString("genres")));

        // Stars → List<Document>  { id, name, birthYear }
        List<String> starIds        = splitCsv(rs.getString("star_ids"));
        List<String> starNames      = splitCsv(rs.getString("star_names"));
        List<String> starBirthYears = splitCsv(rs.getString("star_birth_years"));

        List<Document> stars = new ArrayList<>();
        for (int i = 0; i < starIds.size(); i++) {
            Document star = new Document();
            star.append("id",   starIds.get(i));
            star.append("name", i < starNames.size() ? starNames.get(i) : null);

            // birthYear may be "NULL" or empty string when the column was NULL
            Integer birthYear = null;
            if (i < starBirthYears.size()) {
                String byStr = starBirthYears.get(i);
                if (byStr != null && !byStr.isEmpty() && !byStr.equalsIgnoreCase("null")) {
                    try { birthYear = Integer.parseInt(byStr); } catch (NumberFormatException ignored) {}
                }
            }
            star.append("birthYear", birthYear);
            stars.add(star);
        }
        doc.append("stars", stars);

        return doc;
    }

    // -------------------------------------------------------------------------
    // Create useful indexes
    // -------------------------------------------------------------------------
    private void createIndexes(MongoCollection<Document> collection) {
        // Text index on title for full-text search
        collection.createIndex(Indexes.text("title"));

        // Single-field indexes for common filter/sort fields
        collection.createIndex(Indexes.ascending("year"));
        collection.createIndex(Indexes.ascending("director"));
        collection.createIndex(Indexes.descending("rating"));
        collection.createIndex(Indexes.ascending("genres"));

        // Index on nested star id for star-based lookups
        collection.createIndex(Indexes.ascending("stars.id"));

        System.out.println("    text(title), asc(year), asc(director), desc(rating), asc(genres), asc(stars.id)");
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /** Splits a MySQL GROUP_CONCAT result into a trimmed List, handling nulls. */
    private static List<String> splitCsv(String csv) {
        List<String> result = new ArrayList<>();
        if (csv == null || csv.isEmpty()) return result;
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) result.add(trimmed);
        }
        return result;
    }

    private static Connection getMysqlConnection() throws SQLException {
        try { Class.forName("com.mysql.cj.jdbc.Driver"); }
        catch (ClassNotFoundException ignored) {}
        return DriverManager.getConnection(MYSQL_URL, MYSQL_USER, MYSQL_PASSWORD);
    }

    private static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.trim().isEmpty()) ? value : defaultValue;
    }
}
