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

public class SingleMovieDataRetriever {
    private static final String COLLECTION_NAME = "movies";
    private static final MongoClient CLIENT = MongoClients.create(DatabaseUtils.DB_URL);

    public static Document retrieveSingleMovie(String id) {
        Bson filter = Filters.eq("_id", id);
        Bson projection = Projections.fields(
                Projections.include("_id", "title", "year", "director", "rating", "genres", "stars")
        );

        long dbStart = System.nanoTime();
        try {
            MongoDatabase db = CLIENT.getDatabase(DatabaseUtils.DB_NAME);
            return db.getCollection(COLLECTION_NAME)
                    .find(filter)
                    .projection(projection)
                    .first();
        } finally {
            TimingLogger.addDbTime(System.nanoTime() - dbStart);
        }
    }
}
