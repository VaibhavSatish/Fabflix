package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import org.bson.Document;
import org.bson.conversions.Bson;
import utils.DatabaseUtils;

public class SingleMovieDataRetriever {
    private static final String COLLECTION_NAME = "movies";
    public static Document retrieveSingleMovie(String id) {
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            Bson filter = Filters.eq("_id", id);
            Bson projection = Projections.fields(
                    Projections.include("_id", "title", "year", "director", "rating", "genres", "stars")
            );

            return db.getCollection(COLLECTION_NAME)
                    .find(filter)
                    .projection(projection)
                    .first();
        }
    }
}
