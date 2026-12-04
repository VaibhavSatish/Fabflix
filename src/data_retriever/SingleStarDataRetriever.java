package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import org.bson.Document;
import org.bson.conversions.Bson;
import utils.DatabaseUtils;
import utils.TimingLogger;

public class SingleStarDataRetriever {
    private static final String COLLECTION_NAME = "stars";
    public static Document retrieveSingleStarData(String id) {
        Bson filter = Filters.eq("_id", id);
        Bson projection = Projections.fields(
                Projections.include("name", "birthYear", "movies"), Projections.excludeId());

        long dbStart = System.nanoTime();
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            return db.getCollection(COLLECTION_NAME)
                    .find(filter)
                    .projection(projection)
                    .first();
        } finally {
            TimingLogger.addDbTime(System.nanoTime() - dbStart);
        }
    }
}
