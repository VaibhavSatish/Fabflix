package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import org.bson.conversions.Bson;
import utils.DatabaseUtils;
import org.bson.Document;

public class LoginDataRetriever {
   private static final String COLLECTION_NAME =  "users";

   public static Document RetrieveLoginData(String email) {
       try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
           MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
           Bson filter = Filters.eq("email", email);

           Bson projection = Projections.fields(
                   Projections.include("_id", "password")
           );

           return db.getCollection(COLLECTION_NAME)
                   .find(filter)
                   .projection(projection)
                   .first();
       }
   }
}
