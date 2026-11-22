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
 * Migrates the stars table into the "stars" collection.
 *
 * <pre>
 * { _id: "nm0000001", name: "Fred Astaire", birthYear: 1899 }   // birthYear is null when unknown
 * </pre>
 *
 * The field names match the star objects already embedded in "movies"
 * ({ id, name, birthYear }), except that the star's id is stored as _id here.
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

        String sql = "SELECT id, name, birth_year FROM stars ORDER BY id";

        int total = 0;
        List<Document> batch = new ArrayList<>(MigrationUtils.BATCH_SIZE);

        try (PreparedStatement ps = conn.prepareStatement(sql,
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            ps.setFetchSize(Integer.MIN_VALUE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    batch.add(buildStarDocument(rs));
                    if (batch.size() >= MigrationUtils.BATCH_SIZE) {
                        total += MigrationUtils.insertBatch(collection, batch);
                        System.out.printf("  Inserted %d stars so far...%n", total);
                    }
                }
            }
        }
        total += MigrationUtils.insertBatch(collection, batch);
        return total;
    }

    // -------------------------------------------------------------------------
    // buildStarDocument
    // -------------------------------------------------------------------------
    public static Document buildStarDocument(ResultSet rs) throws SQLException {
        int birthYear = rs.getInt("birth_year");
        Integer birthYearOrNull = rs.wasNull() ? null : birthYear;

        return new Document("_id", rs.getString("id"))
                .append("name", rs.getString("name"))
                .append("birthYear", birthYearOrNull);
    }

    // -------------------------------------------------------------------------
    // createStarIndex
    // -------------------------------------------------------------------------
    public static void createStarIndex(MongoCollection<Document> collection) {
        // _id (the star id) is already indexed. Add name for search and sorting.
        collection.createIndex(Indexes.ascending("name"));
        System.out.println("    name");
    }
}