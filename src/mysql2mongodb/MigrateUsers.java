package mysql2mongodb;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import org.bson.Document;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Migrates customers (+ their credit card from credit_cards, + their sales)
 * into the "users" collection.
 *
 * <pre>
 * {
 *   _id: 1, first_name, last_name, address, email, password,
 *   credit_cards: [ { credit_card_id, cardholder_first_name, cardholder_last_name, expiration_date } ],
 *   sales: [ { sales_id, movie_id, movie_title, sales_date, quantity } ]
 * }
 * </pre>
 *
 * <p>Notes:
 * <ul>
 *   <li>{@code _id} is the MySQL {@code customers.id}, so nothing needs re-mapping.</li>
 *   <li>Each customer has one card in MySQL, so {@code credit_cards} has at most one entry.
 *       If several customers share a card, each gets their own embedded copy.</li>
 *   <li>A customer whose {@code credit_card_id} has no row in {@code credit_cards} gets an
 *       empty {@code credit_cards} array (the card details don't exist to embed).</li>
 *   <li>Passwords are copied as-is. Hash them here (e.g. bcrypt) if you want to.</li>
 * </ul>
 */
public final class MigrateUsers {

    private MigrateUsers() {}

    public static final String COLLECTION_NAME = "users";

    // -------------------------------------------------------------------------
    // migrateUsers
    // -------------------------------------------------------------------------
    public static int migrateUsers(Connection conn, MongoDatabase db) throws SQLException {
        MongoCollection<Document> collection = db.getCollection(COLLECTION_NAME);
        collection.drop(); // keeps the migration idempotent

        // Load every customer's sales up front (one query), then attach them while
        // streaming customers. Holds all sales in memory, which is fine for a class dataset.
        Map<Integer, List<Document>> salesByCustomer = loadSalesByCustomer(conn);

        String sql = """
            SELECT
                c.id, c.first_name, c.last_name, c.address, c.email, c.password,
                c.credit_card_id,
                cc.id         AS card_id,
                cc.first_name AS card_first_name,
                cc.last_name  AS card_last_name,
                cc.expiration AS card_expiration
            FROM customers c
            LEFT JOIN credit_cards cc ON cc.id = c.credit_card_id
            ORDER BY c.id
            """;

        int total = 0;
        int missingCards = 0;
        List<Document> batch = new ArrayList<>(MigrationUtils.BATCH_SIZE);

        try (PreparedStatement ps = conn.prepareStatement(sql,
                ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {

            ps.setFetchSize(Integer.MIN_VALUE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (rs.getString("card_id") == null) missingCards++;

                    int customerId = rs.getInt("id");
                    List<Document> sales = salesByCustomer.getOrDefault(customerId, new ArrayList<>());
                    batch.add(buildUserDocument(rs, sales));

                    if (batch.size() >= MigrationUtils.BATCH_SIZE) {
                        total += MigrationUtils.insertBatch(collection, batch);
                        System.out.printf("  Inserted %d users so far...%n", total);
                    }
                }
            }
        }
        total += MigrationUtils.insertBatch(collection, batch);

        if (missingCards > 0) {
            System.out.printf("  WARNING: %d customer(s) reference a credit card that is not in credit_cards "
                    + "(their credit_cards array is empty).%n", missingCards);
        }
        return total;
    }

    // -------------------------------------------------------------------------
    // buildUserDocument
    // -------------------------------------------------------------------------
    public static Document buildUserDocument(ResultSet rs, List<Document> sales) throws SQLException {
        Document doc = new Document();

        doc.append("_id",        rs.getInt("id"));
        doc.append("first_name", rs.getString("first_name"));
        doc.append("last_name",  rs.getString("last_name"));
        doc.append("address",    rs.getString("address"));
        doc.append("email",      rs.getString("email"));
        doc.append("password",   rs.getString("password"));

        List<Document> cards = new ArrayList<>();
        String cardId = rs.getString("card_id");
        if (cardId != null) {
            cards.add(new Document("credit_card_id", cardId)
                    .append("cardholder_first_name", rs.getString("card_first_name"))
                    .append("cardholder_last_name",  rs.getString("card_last_name"))
                    .append("expiration_date",       MigrationUtils.convertMySQLDatetoUtcDate(rs.getDate("card_expiration"))));
        }
        doc.append("credit_cards", cards);
        doc.append("sales", sales);

        return doc;
    }

    /** Builds one embedded sale document from the current row of the sales query. */
    private static Document buildSaleDocument(ResultSet rs) throws SQLException {
        return new Document("sales_id",    rs.getInt("id"))
                .append("movie_id",    rs.getString("movie_id"))
                .append("movie_title", rs.getString("title"))
                .append("sales_date",  MigrationUtils.convertMySQLDatetoUtcDate(rs.getDate("sale_date")))
                .append("quantity",    rs.getInt("quantity"));
    }

    private static Map<Integer, List<Document>> loadSalesByCustomer(Connection conn) throws SQLException {
        String sql = """
            SELECT s.id, s.customer_id, s.movie_id, m.title, s.sale_date, s.quantity
            FROM sales s
            JOIN movies m ON m.id = s.movie_id
            ORDER BY s.customer_id, s.sale_date, s.id
            """;

        Map<Integer, List<Document>> map = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                map.computeIfAbsent(rs.getInt("customer_id"), k -> new ArrayList<>())
                        .add(buildSaleDocument(rs));
            }
        }
        return map;
    }

    // -------------------------------------------------------------------------
    // createUserIndex
    // -------------------------------------------------------------------------
    public static void createUserIndex(MongoCollection<Document> collection) {
        // One account per email (fails if MySQL contains duplicate emails)
        collection.createIndex(Indexes.ascending("email"), new IndexOptions().unique(true));

        // Multikey index: checkout looks up a card number inside the embedded array
        collection.createIndex(Indexes.ascending("credit_cards.credit_card_id"));

        System.out.println("    unique(email), credit_cards.credit_card_id");
    }
}