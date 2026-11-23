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

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Handles the order-placement flow in MongoDB:
 *
 * <ol>
 *   <li>Resolve the logged-in customer document by customerId or email.</li>
 *   <li>Validate the credit card against any user's embedded credit_cards array
 *       or the unlinked_credit_cards collection.</li>
 *   <li>Resolve each cart key (movie id or title) to a movie document.</li>
 *   <li>Insert sale sub-documents into the logged-in user's sales array.</li>
 * </ol>
 */
public class OrderDataRetriever {

    private static final String USERS_COLLECTION = "users";
    private static final String MOVIES_COLLECTION = "movies";
    private static final String UNLINKED_CARDS_COLLECTION = "all_credit_cards";

    /**
     * Result object returned to the servlet so it can decide the HTTP response.
     */
    public static class OrderResult {
        public final boolean success;
        public final String message;

        public OrderResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }

    /**
     * Validates credit card details against any account or unlinked card and,
     * if valid, records the sales against the user identified by {@code userEmail}
     * (or {@code customerId} when already resolved by the session).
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

            // 1. Resolve the user document receiving the order
            Document userDoc = resolveUser(users, userEmail, customerId);

            if (userDoc == null) {
                return new OrderResult(false,
                        "Could not identify user. Please log in again.");
            }

            Integer resolvedCustomerId = userDoc.getInteger("_id");

            // 2. Validate credit card across any user account or unlinked cards
            boolean cardValid = validateCard(
                    db, users, cardNumber, firstName, lastName, expirationDate);

            if (!cardValid) {
                return new OrderResult(false,
                        "Invalid credit card information. Please try again.");
            }

            // 3. Build sale documents and push them into the logged-in user's sales array
            MongoCollection<Document> movies = db.getCollection(MOVIES_COLLECTION);
            List<Document> saleDocs = new ArrayList<>();
            int nextSaleId = getNextSaleId(userDoc);

            for (Map.Entry<String, Integer> entry : cart.entrySet()) {
                String itemKey = entry.getKey();
                int quantity = (entry.getValue() != null && entry.getValue() > 0)
                        ? entry.getValue() : 1;

                Document movieDoc = resolveMovie(movies, itemKey);
                String movieId = movieDoc != null ? movieDoc.getString("_id") : itemKey;
                String movieTitle = movieDoc != null ? movieDoc.getString("title") : itemKey;

                Document saleDoc = new Document()
                        .append("sales_id", nextSaleId++)
                        .append("movie_id", movieId)
                        .append("movie_title", movieTitle)
                        .append("sales_date", LocalDate.now().toString())
                        .append("quantity", quantity);

                saleDocs.add(saleDoc);
            }

            Bson userFilter = Filters.eq("_id", resolvedCustomerId);
            Bson update = Updates.pushEach("sales", saleDocs);
            users.updateOne(userFilter, update);

            return new OrderResult(true, "Order placed successfully!");
        }
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Looks up the target user document by customerId first, then by email.
     */
    private static Document resolveUser(MongoCollection<Document> users,
                                        String userEmail,
                                        Integer customerId) {
        if (customerId != null) {
            Document doc = users.find(Filters.eq("_id", customerId)).first();
            if (doc != null) {
                return doc;
            }
        }

        if (userEmail != null && !userEmail.trim().isEmpty()) {
            return users.find(Filters.eq("email", userEmail.trim())).first();
        }

        return null;
    }

    /**
     * Returns {@code true} when the supplied card details match a card in any
     * user's embedded {@code credit_cards} array or in {@code unlinked_credit_cards}.
     */
    private static boolean validateCard(MongoDatabase db,
                                        MongoCollection<Document> users,
                                        String cardNumber,
                                        String firstName,
                                        String lastName,
                                        String expirationDate) {
        if (cardNumber == null || firstName == null || lastName == null
                || expirationDate == null) {
            return false;
        }

        String cardTrimmed = cardNumber.trim();
        String firstTrimmed = firstName.trim();
        String lastTrimmed = lastName.trim();
        String normalizedInputExp = normalizeDate(expirationDate.trim());

        if (normalizedInputExp.isEmpty()) {
            return false;
        }

        // Check embedded credit_cards across all user accounts
        List<Document> matchingUsers = users.find(
                        Filters.eq("credit_cards.credit_card_id", cardTrimmed))
                .into(new ArrayList<>());

        for (Document ownerDoc : matchingUsers) {
            List<Document> cards = ownerDoc.getList("credit_cards", Document.class);
            if (cards == null) {
                continue;
            }
            for (Document card : cards) {
                if (cardTrimmed.equals(card.getString("credit_card_id"))
                        && firstTrimmed.equalsIgnoreCase(card.getString("cardholder_first_name"))
                        && lastTrimmed.equalsIgnoreCase(card.getString("cardholder_last_name"))
                        && normalizedInputExp.equals(normalizeDate(card.get("expiration_date")))) {
                    return true;
                }
            }
        }

        // Fallback: check unlinked_credit_cards collection
        MongoCollection<Document> unlinked = db.getCollection(UNLINKED_CARDS_COLLECTION);
        Document unlinkedCard = unlinked.find(Filters.eq("_id", cardTrimmed)).first();

        if (unlinkedCard != null) {
            String storedFirst = unlinkedCard.getString("cardholder_first_name");
            String storedLast = unlinkedCard.getString("cardholder_last_name");
            String storedExp = normalizeDate(unlinkedCard.get("expiration_date"));

            return firstTrimmed.equalsIgnoreCase(storedFirst)
                    && lastTrimmed.equalsIgnoreCase(storedLast)
                    && normalizedInputExp.equals(storedExp);
        }

        return false;
    }

    /**
     * Normalizes a Date or ISO date/date-time string into "yyyy-MM-dd".
     */
    private static String normalizeDate(Object dateObj) {
        if (dateObj == null) {
            return "";
        }
        if (dateObj instanceof Date) {
            return ((Date) dateObj).toInstant()
                    .atZone(ZoneOffset.UTC)
                    .toLocalDate()
                    .toString();
        }
        if (dateObj instanceof String) {
            String raw = ((String) dateObj).trim();
            if (raw.isEmpty()) {
                return "";
            }
            try {
                return LocalDate.parse(raw).toString();
            } catch (DateTimeParseException ignored) {
                // Try full ISO offset / instant timestamps
            }
            try {
                return OffsetDateTime.parse(raw).toLocalDate().toString();
            } catch (DateTimeParseException ignored) {
                // Try Instant format (e.g., 2026-12-31T00:00:00Z)
            }
            try {
                return Instant.parse(raw).atZone(ZoneOffset.UTC).toLocalDate().toString();
            } catch (DateTimeParseException ignored) {
                return raw.length() >= 10 ? raw.substring(0, 10) : raw;
            }
        }
        return dateObj.toString().trim();
    }

    /**
     * Finds a movie by its _id first, then by title if the id lookup fails.
     */
    private static Document resolveMovie(MongoCollection<Document> movies,
                                         String itemKey) {
        Document doc = movies.find(Filters.eq("_id", itemKey)).first();
        if (doc != null) {
            return doc;
        }
        return movies.find(Filters.eq("title", itemKey)).first();
    }

    /**
     * Returns the next available sales_id for the given user (max existing + 1).
     */
    private static int getNextSaleId(Document userDoc) {
        List<Document> sales = userDoc.getList("sales", Document.class);
        if (sales == null || sales.isEmpty()) {
            return 1;
        }
        int max = 0;
        for (Document sale : sales) {
            Integer sid = sale.getInteger("sales_id");
            if (sid != null && sid > max) {
                max = sid;
            }
        }
        return max + 1;
    }
}