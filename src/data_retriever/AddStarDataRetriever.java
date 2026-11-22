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

public class AddStarDataRetriever {

    private static final String STARS_COLLECTION = "stars";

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
