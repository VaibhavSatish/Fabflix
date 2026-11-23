package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import org.bson.Document;
import org.bson.conversions.Bson;
import utils.DatabaseUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Handles the order-placement flow entirely in MongoDB:
 *
 * <ol>
 *   <li>Validate the credit card against the user's embedded credit_cards array
 *       (or the unlinked_credit_cards collection).</li>
 *   <li>Resolve the customer's _id by email (or fall back to the card number).</li>
 *   <li>Resolve each cart key (movie id or title) to a movie document.</li>
 *   <li>Insert sale sub-documents into the matching user document.</li>
 * </ol>
 */
public class OrderDataRetriever {

    private static final String USERS_COLLECTION              = "users";
    private static final String MOVIES_COLLECTION             = "movies";
    private static final String UNLINKED_CARDS_COLLECTION     = "unlinked_credit_cards";

    /**
     * Result object returned to the servlet so it can decide the HTTP response.
     */
    public static class OrderResult {
        public final boolean success;
        public final String  message;

        public OrderResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }

    /**
     * Validates credit card details and, if valid, records the sales against the
     * user identified by {@code userEmail} (or {@code customerId} when already
     * resolved by the session).
     *
     * @param firstName        cardholder first name from the payment form
     * @param lastName         cardholder last name from the payment form
     * @param cardNumber       credit-card id from the payment form
     * @param expirationDate   expiration date string (any reasonable format)
     * @param userEmail        email of the logged-in user (from session)
     * @param customerId       user _id already stored in session (may be null)
     * @param cart             map of (movieId-or-title → quantity) from session
     * @return {@link OrderResult} describing whether the order succeeded
     */
    public static OrderResult placeOrder(
            String firstName,
            String lastName,
            String cardNumber,
            String expirationDate,
            String userEmail,
            Integer customerId,
            Map<String, Integer> cart) throws Exception {

        if (cart == null || cart.isEmpty()) {
            return new OrderResult(false,
                    "Your cart is empty. Please add items before placing an order.");
        }

        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            MongoCollection<Document> users = db.getCollection(USERS_COLLECTION);

            // ------------------------------------------------------------------
            // 1.  Resolve the user document
            // ------------------------------------------------------------------
            Document userDoc = resolveUser(users, userEmail, customerId, cardNumber,
                    firstName, lastName);

            if (userDoc == null) {
                return new OrderResult(false,
                        "Could not identify user. Please log in again.");
            }

            Integer resolvedCustomerId = userDoc.getInteger("_id");

            // ------------------------------------------------------------------
            // 2.  Validate credit card
            // ------------------------------------------------------------------
            boolean cardValid = validateCard(db, userDoc, cardNumber, firstName,
                    lastName, expirationDate);

            if (!cardValid) {
                return new OrderResult(false,
                        "Invalid credit card information. Please try again.");
            }

            // ------------------------------------------------------------------
            // 3.  Build sale documents and push them into the user's sales array
            // ------------------------------------------------------------------
            MongoCollection<Document> movies = db.getCollection(MOVIES_COLLECTION);
            List<Document> saleDocs = new ArrayList<>();
            int nextSaleId = getNextSaleId(userDoc);

            for (Map.Entry<String, Integer> entry : cart.entrySet()) {
                String itemKey = entry.getKey();
                int quantity   = (entry.getValue() != null && entry.getValue() > 0)
                                 ? entry.getValue() : 1;

                Document movieDoc = resolveMovie(movies, itemKey);
                String movieId    = movieDoc != null ? movieDoc.getString("_id") : itemKey;
                String movieTitle = movieDoc != null ? movieDoc.getString("title") : itemKey;

                Document saleDoc = new Document()
                        .append("sales_id",   nextSaleId++)
                        .append("movie_id",   movieId)
                        .append("movie_title", movieTitle)
                        .append("sales_date",  LocalDate.now().toString())
                        .append("quantity",    quantity);

                saleDocs.add(saleDoc);
            }

            // Push all sales into the user document in a single update
            Bson userFilter = Filters.eq("_id", resolvedCustomerId);
            Bson update     = Updates.pushEach("sales", saleDocs);
            users.updateOne(userFilter, update);

            return new OrderResult(true, "Order placed successfully!");
        }
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Looks up a user document by email, then by customerId, then by card number /
     * cardholder name as a last resort.
     */
    private static Document resolveUser(MongoCollection<Document> users,
                                        String userEmail,
                                        Integer customerId,
                                        String cardNumber,
                                        String firstName,
                                        String lastName) {
        // Priority 1: session already knows the _id
        if (customerId != null) {
            Document doc = users.find(Filters.eq("_id", customerId)).first();
            if (doc != null) return doc;
        }

        // Priority 2: match by email
        if (userEmail != null && !userEmail.trim().isEmpty()) {
            Document doc = users.find(Filters.eq("email", userEmail.trim())).first();
            if (doc != null) return doc;
        }

        // Priority 3: match by embedded credit card id
        if (cardNumber != null && !cardNumber.trim().isEmpty()) {
            Document doc = users.find(
                    Filters.eq("credit_cards.credit_card_id", cardNumber.trim())).first();
            if (doc != null) return doc;
        }

        // Priority 4: match by cardholder name
        if (firstName != null && lastName != null) {
            Document doc = users.find(Filters.and(
                    Filters.eq("first_name", firstName.trim()),
                    Filters.eq("last_name",  lastName.trim()))).first();
            if (doc != null) return doc;
        }

        return null;
    }

    /**
     * Returns {@code true} when the supplied card details match a card in the user's
     * embedded {@code credit_cards} array or in the {@code unlinked_credit_cards}
     * collection.
     */
    private static boolean validateCard(MongoDatabase db,
                                        Document userDoc,
                                        String cardNumber,
                                        String firstName,
                                        String lastName,
                                        String expirationDate) {
        if (cardNumber == null || firstName == null || lastName == null
                || expirationDate == null) {
            return false;
        }

        String cardTrimmed  = cardNumber.trim();
        String firstTrimmed = firstName.trim();
        String lastTrimmed  = lastName.trim();
        String expTrimmed   = expirationDate.trim();

        // Check embedded credit_cards array first
        List<Document> cards = userDoc.getList("credit_cards", Document.class);
        if (cards != null) {
            for (Document card : cards) {
                if (cardTrimmed.equals(card.getString("credit_card_id"))
                        && firstTrimmed.equalsIgnoreCase(
                                card.getString("cardholder_first_name"))
                        && lastTrimmed.equalsIgnoreCase(
                                card.getString("cardholder_last_name"))
                        && expTrimmed.equals(
                                normalizeDate(card.get("expiration_date")))) {
                    return true;
                }
            }
        }

        // Fall back: unlinked_credit_cards collection
        MongoCollection<Document> unlinked =
                db.getCollection(UNLINKED_CARDS_COLLECTION);
        Document unlinkedCard = unlinked.find(Filters.and(
                Filters.eq("_id",                   cardTrimmed),
                Filters.eq("cardholder_first_name", firstTrimmed),
                Filters.eq("cardholder_last_name",  lastTrimmed)
        )).first();

        if (unlinkedCard != null) {
            String storedExp = normalizeDate(unlinkedCard.get("expiration_date"));
            return expTrimmed.equals(storedExp);
        }

        return false;
    }

    /**
     * Converts whatever type the expiration date is stored as (Date, String) into a
     * normalised "yyyy-MM-dd" string for comparison.
     */
    private static String normalizeDate(Object dateObj) {
        if (dateObj == null)              return "";
        if (dateObj instanceof String)    return (String) dateObj;
        if (dateObj instanceof Date) {
            // Convert java.util.Date → ISO local date string
            return ((Date) dateObj).toInstant()
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                    .toString();
        }
        return dateObj.toString();
    }

    /**
     * Finds a movie by its _id first, then by title if the id lookup fails.
     */
    private static Document resolveMovie(MongoCollection<Document> movies,
                                         String itemKey) {
        // Try as _id
        Document doc = movies.find(Filters.eq("_id", itemKey)).first();
        if (doc != null) return doc;

        // Fall back: match by title
        return movies.find(Filters.eq("title", itemKey)).first();
    }

    /**
     * Returns the next available sales_id for the given user (max existing + 1).
     */
    private static int getNextSaleId(Document userDoc) {
        List<Document> sales = userDoc.getList("sales", Document.class);
        if (sales == null || sales.isEmpty()) return 1;
        int max = 0;
        for (Document sale : sales) {
            Integer sid = sale.getInteger("sales_id");
            if (sid != null && sid > max) max = sid;
        }
        return max + 1;
    }
}
