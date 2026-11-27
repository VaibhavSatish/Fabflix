package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import utils.DatabaseUtils;
import utils.TimingLogger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class GenresDataRetriever {
   private static final String COLLECTION_NAME = "movies";

   public static ArrayList<String> RetrieveGenreData() {
       List<Document> pipeline = Arrays.asList(
           new Document("$unwind", "$genres"),
           new Document("$match", new Document("genres", new Document("$type", "string"))),
           new Document("$group", new Document("_id", "$genres")),
           new Document("$sort", new Document("_id", 1))
       );

       List<Document> rawDocs;
       long dbStart = System.nanoTime();
       try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
           MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
           rawDocs = db.getCollection(COLLECTION_NAME).aggregate(pipeline).into(new ArrayList<>());
       } finally {
           TimingLogger.addDbTime(System.nanoTime() - dbStart);
       }

       ArrayList<String> genres = new ArrayList<>();
       for (Document doc : rawDocs) {
           String genre = doc.getString("_id");
           if (genre != null && !genre.isBlank()) {
               genres.add(genre);
           }
       }
       return genres;
   }
}
