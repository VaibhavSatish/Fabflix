package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import utils.DatabaseUtils;
import java.util.ArrayList;

public class GenresDataRetriever {
   private static final String COLLECTION_NAME =  "movies";

   public static ArrayList<String> RetrieveGenreData() {
       try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
           MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);

           return db.getCollection(COLLECTION_NAME)
                   .distinct("genre", String.class)
                   .into(new ArrayList<>());
       }
   }
}
