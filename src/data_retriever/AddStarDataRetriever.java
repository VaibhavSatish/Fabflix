package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import utils.DatabaseUtils;

import java.util.Arrays;
import java.util.List;

/**
 * Handles adding a star into the MongoDB "stars" collection.
 *
 * Logic mirrors the original AddStarServlet MySQL logic:
 *   1. Generate a new nm-prefixed star ID.
 *   2. Insert the star document.
 *   3. Return the new star's ID.
 */
public class AddStarDataRetriever {

    private static final String STARS_COLLECTION = "stars";

    /**
     * Inserts a new star into MongoDB.
     *
     * @param name      Star's full name (required).
     * @param birthYear Optional birth year, may be null.
     * @return The newly generated star ID (e.g. "nm0001234").
     * @throws Exception if the insert fails.
     */
    public static String addStar(String name, Integer birthYear) throws Exception {
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            MongoCollection<Document> stars = db.getCollection(STARS_COLLECTION);

            // Generate next nm ID
            String starId = generateStarId(stars);

            Document doc = new Document("_id", starId)
                    .append("name", name)
                    .append("birthYear", birthYear);

            stars.insertOne(doc);
            return starId;
        }
    }

    // -------------------------------------------------------------------------
    // ID generator — mirrors nm LPAD logic from the original SQL query
    // -------------------------------------------------------------------------

    /** Finds the highest nm-numeric star _id and returns the next one. */
    private static String generateStarId(MongoCollection<Document> stars) {
        Document result = stars.aggregate(List.of(
                new Document("$match",   new Document("_id",
                        new Document("$regex", "^nm[0-9]+$"))),
                new Document("$project", new Document("num",
                        new Document("$toInt",
                                new Document("$substr", Arrays.asList("$_id", 2, -1))))),
                new Document("$group",   new Document("_id", null)
                        .append("max", new Document("$max", "$num")))
        )).first();

        int next = (result != null ? result.getInteger("max", 0) : 0) + 1;
        return "nm" + String.format("%07d", next);
    }
}
