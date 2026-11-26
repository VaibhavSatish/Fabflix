package mysql2mongodb;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Migrates the employees table into the "employees" collection.
 *
 * <pre>
 * { _id: "admin@example.com", password, fullname }
 * </pre>
 *
 */
public final class MigrateEmployees {

    private MigrateEmployees() {}

    public static final String COLLECTION_NAME = "employees";

    // -------------------------------------------------------------------------
    // migrateEmployees
    // -------------------------------------------------------------------------
    public static int migrateEmployees(Connection conn, MongoDatabase db) throws SQLException {
        MongoCollection<Document> collection = db.getCollection(COLLECTION_NAME);
        collection.drop(); // keeps the migration idempotent

        String sql = "SELECT email, password, fullname FROM employees ORDER BY email";

        int total = 0;
        List<Document> batch = new ArrayList<>(MigrationUtils.BATCH_SIZE);

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                batch.add(buildEmployeeDocument(rs));
                if (batch.size() >= MigrationUtils.BATCH_SIZE) {
                    total += MigrationUtils.insertBatch(collection, batch);
                }
            }
        }
        total += MigrationUtils.insertBatch(collection, batch);
        return total;
    }

    // -------------------------------------------------------------------------
    // buildEmployeeDocument
    // -------------------------------------------------------------------------
    public static Document buildEmployeeDocument(ResultSet rs) throws SQLException {
        return new Document("_id", rs.getString("email"))
                .append("password", rs.getString("password"))
                .append("fullname", rs.getString("fullname"));
    }

    // -------------------------------------------------------------------------
    // createEmployeeIndex
    // -------------------------------------------------------------------------
    public static void createEmployeeIndex(MongoCollection<Document> collection) {
        // _id is the email, so MongoDB already enforces uniqueness and indexes it.
        System.out.println("    (none needed: _id is the email)");
    }
}