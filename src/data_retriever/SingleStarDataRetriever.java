package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import org.bson.Document;
import org.bson.conversions.Bson;
import utils.DatabaseUtils;

public class SingleStarDataRetriever {
    private static final String COLLECTION_NAME = "stars";
    public static Document retrieveSingleStarData(String id) {
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            Bson filter = Filters.eq("_id", id);
            Bson projection = Projections.fields(
                    Projections.include("name", "birthYear", "movies"), Projections.excludeId());
            return db.getCollection(COLLECTION_NAME)
                    .find(filter)
                    .projection(projection)
                    .first();
        }
    }
}
