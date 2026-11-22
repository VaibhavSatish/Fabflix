package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import utils.DatabaseUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class GenresDataRetriever {
   private static final String COLLECTION_NAME = "movies";

   public static ArrayList<String> RetrieveGenreData() {
       try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
           MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);

           // Unwind genres array, filter out non-string (e.g. UNDEFINED) entries,
           // group to get distinct values, then sort alphabetically.
           List<Document> pipeline = Arrays.asList(
               new Document("$unwind", "$genres"),
               new Document("$match", new Document("genres", new Document("$type", "string"))),
               new Document("$group", new Document("_id", "$genres")),
               new Document("$sort", new Document("_id", 1))
           );

           ArrayList<String> genres = new ArrayList<>();
           for (Document doc : db.getCollection(COLLECTION_NAME).aggregate(pipeline)) {
               String genre = doc.getString("_id");
               if (genre != null && !genre.isBlank()) {
                   genres.add(genre);
               }
           }
           return genres;
       }
   }
}
