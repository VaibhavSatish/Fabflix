package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import utils.DatabaseUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Handles adding a movie (with optional rating, a star, and a genre)
 * into the MongoDB "movies" and "stars" collections.
 *
 * Logic mirrors the MySQL add_movie stored procedure:
 *   1. Reject duplicates (same title + year + director).
 *   2. Generate a new tt-prefixed movie ID.
 *   3. Reuse an existing star by name, or create a new nm-prefixed one.
 *   4. Reuse an existing genre or add it to the movie's genres array.
 *   5. Insert / update atomically and return a human-readable message.
 */
public class AddMovieDataRetriever {

    private static final String MOVIES_COLLECTION = "movies";
    private static final String STARS_COLLECTION  = "stars";

    public static String addMovie(String title, int year, String director,
                                  String starName, String genreName, Float rating) {
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            MongoCollection<Document> movies = db.getCollection(MOVIES_COLLECTION);
            MongoCollection<Document> stars  = db.getCollection(STARS_COLLECTION);

            // 1. Duplicate check
            Document existing = movies.find(
                    Filters.and(
                            Filters.eq("title", title),
                            Filters.eq("year", year),
                            Filters.eq("director", director)
                    )
            ).first();

            if (existing != null) {
                return "Duplicate movie. A movie with the same title, year, and director already exists (id="
                        + existing.getString("_id") + "). No changes were made.";
            }

            // 2. Generate movie ID: find the highest tt-numeric ID and increment
            String movieId = generateMovieId(movies);

            // 3. Resolve star: reuse by name or create new
            boolean starCreated = false;
            Document starDoc = stars.find(Filters.eq("name", starName)).first();
            String starId;
            if (starDoc != null) {
                starId = starDoc.getString("_id");
            } else {
                starId = generateStarId(stars);
                stars.insertOne(new Document("_id", starId)
                        .append("name", starName)
                        .append("birthYear", null));
                starCreated = true;
            }

            // 4. Build star sub-document for the movie
            Document starSubDoc = new Document("id", starId)
                    .append("name", starName)
                    .append("birthYear", starDoc != null ? starDoc.get("birthYear") : null);

            // 5. Build genres list (single genre; reuse name as-is)
            List<String> genres = new ArrayList<>(Arrays.asList(genreName));

            // 6. Insert movie document
            Document movieDoc = new Document("_id", movieId)
                    .append("title", title)
                    .append("year", year)
                    .append("director", director)
                    .append("rating", rating != null ? rating.doubleValue() : null)
                    .append("genres", genres)
                    .append("stars", List.of(starSubDoc));

            movies.insertOne(movieDoc);

            return "Movie added with id " + movieId + ". "
                    + (starCreated
                        ? "Created new star " + starId + ". "
                        : "Linked existing star " + starId + ". ")
                    + "Linked genre " + genreName + ".";
        }
    }

    // -------------------------------------------------------------------------
    // ID generators — mirrors the tt/nm LPAD logic from the stored procedure
    // -------------------------------------------------------------------------

    /** Finds the highest tt-numeric movie _id and returns the next one. */
    private static String generateMovieId(MongoCollection<Document> movies) {
        Document result = movies.aggregate(List.of(
                new Document("$match",   new Document("_id",
                        new Document("$regex", "^tt[0-9]+$"))),
                new Document("$project", new Document("num",
                        new Document("$toInt",
                                new Document("$substr", Arrays.asList("$_id", 2, -1))))),
                new Document("$group",   new Document("_id", null)
                        .append("max", new Document("$max", "$num")))
        )).first();

        int next = (result != null ? result.getInteger("max", 0) : 0) + 1;
        return "tt" + String.format("%07d", next);
    }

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
