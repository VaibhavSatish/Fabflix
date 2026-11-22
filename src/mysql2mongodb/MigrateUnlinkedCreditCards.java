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
 * Migrates credit_cards that no customer uses into the "unlinked_credit_cards" collection.
 * (Cards that a customer uses are embedded in "users" by {@link MigrateUsers}.)
 *
 * <pre>
 * { _id: "755010", cardholder_first_name, cardholder_last_name, expiration_date }
 * </pre>
 */
public final class MigrateUnlinkedCreditCards {

    private MigrateUnlinkedCreditCards() {}

    public static final String COLLECTION_NAME = "unlinked_credit_cards";

    // -------------------------------------------------------------------------
    // migrateUnlinkedCreditCards
    // -------------------------------------------------------------------------
    public static int migrateUnlinkedCreditCards(Connection conn, MongoDatabase db) throws SQLException {
        MongoCollection<Document> collection = db.getCollection(COLLECTION_NAME);
        collection.drop(); // keeps the migration idempotent

        String sql = """
            SELECT cc.id, cc.first_name, cc.last_name, cc.expiration
            FROM credit_cards cc
            WHERE NOT EXISTS (SELECT 1 FROM customers c WHERE c.credit_card_id = cc.id)
            ORDER BY cc.id
            """;

        int total = 0;
        List<Document> batch = new ArrayList<>(MigrationUtils.BATCH_SIZE);

        try (PreparedStatement ps = conn.prepareStatement(sql,
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            ps.setFetchSize(Integer.MIN_VALUE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    batch.add(buildUnlinkedCreditCardDocument(rs));
                    if (batch.size() >= MigrationUtils.BATCH_SIZE) {
                        total += MigrationUtils.insertBatch(collection, batch);
                        System.out.printf("  Inserted %d unlinked cards so far...%n", total);
                    }
                }
            }
        }
        total += MigrationUtils.insertBatch(collection, batch);
        return total;
    }

    // -------------------------------------------------------------------------
    // buildUnlinkedCreditCardDocument
    // -------------------------------------------------------------------------
    public static Document buildUnlinkedCreditCardDocument(ResultSet rs) throws SQLException {
        return new Document("_id", rs.getString("id"))
                .append("cardholder_first_name", rs.getString("first_name"))
                .append("cardholder_last_name",  rs.getString("last_name"))
                .append("expiration_date",       MigrationUtils.convertMySQLDatetoUtcDate(rs.getDate("expiration")));
    }

    // -------------------------------------------------------------------------
    // createUnlinkedCreditCardIndex
    // -------------------------------------------------------------------------
    public static void createUnlinkedCreditCardIndex(MongoCollection<Document> collection) {
        // The card number is the _id, which MongoDB already indexes (and keeps unique),
        // and checkout only looks cards up by number. Nothing extra is needed.
        System.out.println("    (none needed: _id is the card number)");
    }
}