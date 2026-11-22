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
 * Migrates every row of credit_cards into the "all_credit_cards" collection,
 * so verifying a card at checkout is one lookup by _id.
 *
 * <pre>
 * { _id: "755010", cardholder_first_name, cardholder_last_name, expiration_date }
 * </pre>
 */
public final class MigrateCreditCards {

    private MigrateCreditCards() {}

    public static final String COLLECTION_NAME = "all_credit_cards";

    // -------------------------------------------------------------------------
    // migrateAllCreditCards
    // -------------------------------------------------------------------------
    public static int migrateCreditCards(Connection conn, MongoDatabase db) throws SQLException {
        MongoCollection<Document> collection = db.getCollection(COLLECTION_NAME);
        collection.drop(); // keeps the migration idempotent

        String sql = "SELECT id, first_name, last_name, expiration FROM credit_cards ORDER BY id";

        int total = 0;
        List<Document> batch = new ArrayList<>(MigrationUtils.BATCH_SIZE);

        try (PreparedStatement ps = conn.prepareStatement(sql,
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            ps.setFetchSize(Integer.MIN_VALUE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    batch.add(buildCreditCardDocument(rs));
                    if (batch.size() >= MigrationUtils.BATCH_SIZE) {
                        total += MigrationUtils.insertBatch(collection, batch);
                        System.out.printf("  Inserted %d cards so far...%n", total);
                    }
                }
            }
        }
        total += MigrationUtils.insertBatch(collection, batch);
        return total;
    }

    // -------------------------------------------------------------------------
    // buildCreditCardDocument
    // -------------------------------------------------------------------------
    public static Document buildCreditCardDocument(ResultSet rs) throws SQLException {
        return new Document("_id", rs.getString("id"))
                .append("cardholder_first_name", rs.getString("first_name"))
                .append("cardholder_last_name",  rs.getString("last_name"))
                .append("expiration_date",       MigrationUtils.convertMySQLDatetoUtcDate(rs.getDate("expiration")));
    }

    // -------------------------------------------------------------------------
    // createAllCreditCardIndex
    // -------------------------------------------------------------------------
    public static void createCreditCardIndex(MongoCollection<Document> collection) {
        // The card number is the _id, which MongoDB already indexes (and keeps unique),
        // and checkout only looks cards up by number. Nothing extra is needed.
        System.out.println("    (none needed: _id is the card number)");
    }
}