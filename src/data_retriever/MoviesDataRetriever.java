package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.bson.conversions.Bson;
import utils.DatabaseUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static com.mongodb.client.model.Aggregates.*;
import static com.mongodb.client.model.Filters.*;
import static com.mongodb.client.model.Projections.*;
import static com.mongodb.client.model.Sorts.*;

/**
 * Retrieves a paginated, filtered, and sorted list of movies from MongoDB.
 *
 * <p>The returned documents have the shape expected by MoviesServlet:
 * <pre>
 * {
 *   _id, title, year, director, rating,
 *   genres:  ["Action", "Comedy", ...],
 *   stars:   [ { id, name, birthYear, movieCount }, ... ]
 * }
 * </pre>
 * Stars inside each movie document are pre-sorted by (movieCount DESC, name ASC, id ASC)
 * so the servlet only needs to take the first three.
 */
public class MoviesDataRetriever {

    private static final String MOVIES_COLLECTION = "movies";
    private static final String STARS_COLLECTION  = "stars";

    /**
     * Returns a page of movie documents matching the supplied filters.
     *
     * @param genreName       filter by exact genre membership (browse by genre)
     * @param startingTitle   filter by title prefix (browse alphabetically)
     * @param titleName       substring search on title
     * @param year            exact year filter (string, parsed internally)
     * @param directorName    substring search on director
     * @param starName        substring search on a star's name within the movie
     * @param filter          free-text live filter (each space-separated token must match
     *                        at least one of: title, director, year, rating, genre, star)
     * @param firstSort       primary sort field: "rating" or "title"
     * @param firstOrder      primary sort direction: "asc" or "desc"
     * @param secondSort      secondary sort field
     * @param secondOrder     secondary sort direction
     * @param limit           page size (10, 25, 50, or 100)
     * @param offset          zero-based record offset
     * @return list of matching movie Documents
     */
    public static List<Document> retrieveMovies(
            String genreName,
            String startingTitle,
            String titleName,
            String year,
            String directorName,
            String starName,
            String filter,
            String firstSort,
            String firstOrder,
            String secondSort,
            String secondOrder,
            int limit,
            int offset) {

        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            MongoCollection<Document> movies = db.getCollection(MOVIES_COLLECTION);

            // ----------------------------------------------------------------
            // 1.  Build the $match stage
            // ----------------------------------------------------------------
            List<Bson> matchConditions = new ArrayList<>();

            boolean isSearchQuery = isNonEmpty(titleName) || isNonEmpty(year)
                    || isNonEmpty(directorName) || isNonEmpty(starName);

            if (isSearchQuery) {
                if (isNonEmpty(titleName)) {
                    matchConditions.add(regex("title",
                            Pattern.compile(Pattern.quote(titleName.trim()), Pattern.CASE_INSENSITIVE)));
                }
                if (isNonEmpty(year)) {
                    try {
                        matchConditions.add(eq("year", Integer.parseInt(year.trim())));
                    } catch (NumberFormatException ignored) {}
                }
                if (isNonEmpty(directorName)) {
                    matchConditions.add(regex("director",
                            Pattern.compile(Pattern.quote(directorName.trim()), Pattern.CASE_INSENSITIVE)));
                }
                if (isNonEmpty(starName)) {
                    // stars is an embedded array: { id, name, birthYear }
                    matchConditions.add(regex("stars.name",
                            Pattern.compile(Pattern.quote(starName.trim()), Pattern.CASE_INSENSITIVE)));
                }

            } else if (isNonEmpty(genreName)) {
                matchConditions.add(eq("genres", genreName.trim()));

            } else if (isNonEmpty(startingTitle)) {
                String prefix = startingTitle.trim();
                if (prefix.equalsIgnoreCase("*")) {
                    // "starts with non-letter" – match titles not beginning with [A-Za-z]
                    matchConditions.add(regex("title", Pattern.compile("^[^A-Za-z]")));
                } else {
                    matchConditions.add(regex("title",
                            Pattern.compile("^" + Pattern.quote(prefix), Pattern.CASE_INSENSITIVE)));
                }
            }
            // If no filter at all → no match conditions → return all movies

            // ----------------------------------------------------------------
            // 2.  Live free-text filter (every token must match at least one field)
            // ----------------------------------------------------------------
            if (isNonEmpty(filter)) {
                for (String token : filter.trim().split("\\s+")) {
                    Pattern p = Pattern.compile(Pattern.quote(token), Pattern.CASE_INSENSITIVE);
                    matchConditions.add(or(
                            regex("title",     p),
                            regex("director",  p),
                            regex("genres",    p),
                            regex("stars.name", p),
                            // year and rating: convert the token to a number attempt
                            buildNumericFilter("year",   token),
                            buildNumericFilter("rating", token)
                    ));
                }
            }

            // ----------------------------------------------------------------
            // 3.  Build sort document
            // ----------------------------------------------------------------
            Document sortDoc = buildSortDocument(firstSort, firstOrder, secondSort, secondOrder);

            // ----------------------------------------------------------------
            // 4.  Aggregation pipeline
            //     $match → $sort → $skip → $limit
            //
            //     We need movie_count per star to rank stars within each movie.
            //     The stars sub-documents already exist in the movies collection;
            //     we enrich them with a movie_count via a $lookup on the stars
            //     collection (which carries a movies[] array we can $size).
            // ----------------------------------------------------------------
            List<Document> pipeline = new ArrayList<>();

            if (!matchConditions.isEmpty()) {
                pipeline.add(new Document("$match",
                        matchConditions.size() == 1
                                ? matchConditions.get(0)
                                : and(matchConditions)));
            }

            // Sort before pagination
            pipeline.add(new Document("$sort", sortDoc));
            pipeline.add(new Document("$skip",  offset));
            pipeline.add(new Document("$limit", limit));

            // Unwind stars so we can look up each star's movie count
            pipeline.add(new Document("$unwind",
                    new Document("path", "$stars").append("preserveNullAndEmptyArrays", true)));

            // Lookup star document to get the size of their movies array
            pipeline.add(new Document("$lookup", new Document()
                    .append("from", STARS_COLLECTION)
                    .append("localField", "stars.id")
                    .append("foreignField", "_id")
                    .append("as", "starDoc")));

            // Add movieCount field from the looked-up star document
            pipeline.add(new Document("$addFields", new Document()
                    .append("stars.movieCount",
                            new Document("$cond", Arrays.asList(
                                    new Document("$gt", Arrays.asList(
                                            new Document("$size", "$starDoc"), 0)),
                                    new Document("$size",
                                            new Document("$arrayElemAt",
                                                    Arrays.asList(
                                                            new Document("$getField",
                                                                    new Document("field", "movies")
                                                                            .append("input",
                                                                                    new Document("$arrayElemAt",
                                                                                            Arrays.asList("$starDoc", 0)))),
                                                            0))),
                                    0)))));

            // Re-group stars back per movie, sorting by (movieCount DESC, name ASC, id ASC)
            pipeline.add(new Document("$sort", new Document()
                    .append("stars.movieCount", -1)
                    .append("stars.name", 1)
                    .append("stars.id", 1)));

            pipeline.add(new Document("$group", new Document()
                    .append("_id", "$_id")
                    .append("title",    new Document("$first", "$title"))
                    .append("year",     new Document("$first", "$year"))
                    .append("director", new Document("$first", "$director"))
                    .append("rating",   new Document("$first", "$rating"))
                    .append("genres",   new Document("$first", "$genres"))
                    .append("stars",    new Document("$push",  "$stars"))));

            // Re-apply outer sort after group (group loses order)
            pipeline.add(new Document("$sort", sortDoc));

            List<Document> result = new ArrayList<>();
            for (Document doc : movies.aggregate(pipeline)) {
                result.add(doc);
            }
            return result;
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static boolean isNonEmpty(String s) {
        return s != null && !s.trim().isEmpty();
    }

    /**
     * Returns a filter that matches documents where {@code field} has a value
     * that starts with {@code token} (mimics SQL prefix LIKE used for year/rating).
     * Falls back to a regex prefix match on the string representation.
     */
    private static Bson buildNumericFilter(String field, String token) {
        // Use a regex on the string conversion isn't directly possible in a simple
        // filter, so we do a workaround: try to parse as int/double and do >=/<
        // comparison, or just use a regex via $where-equivalent with $expr.
        // Simplest safe approach: convert to string with $toString in $expr.
        return new Document("$expr",
                new Document("$regexMatch", new Document()
                        .append("input", new Document("$toString",
                                new Document("$ifNull", Arrays.asList("$" + field, ""))))
                        .append("regex", "^" + Pattern.quote(token))));
    }

    /**
     * Builds a MongoDB sort document from the user-supplied sort parameters.
     * Default: rating DESC, title ASC.
     */
    private static Document buildSortDocument(
            String firstSort, String firstOrder,
            String secondSort, String secondOrder) {

        boolean hasFirst = isNonEmpty(firstSort) && isNonEmpty(firstOrder);

        if (!hasFirst) {
            return new Document("rating", -1).append("title", 1);
        }

        String col1 = "rating".equalsIgnoreCase(firstSort) ? "rating" : "title";
        int dir1 = "desc".equalsIgnoreCase(firstOrder) ? -1 : 1;

        boolean hasSecond = isNonEmpty(secondSort) && isNonEmpty(secondOrder);
        if (!hasSecond) {
            return new Document(col1, dir1);
        }

        String col2 = "title".equalsIgnoreCase(secondSort) ? "title" : "rating";
        int dir2 = "desc".equalsIgnoreCase(secondOrder) ? -1 : 1;

        // Tie-breaker: if both columns are the same, pick the other
        if (col1.equals(col2)) {
            col2 = col1.equals("title") ? "rating" : "title";
            dir2 = col2.equals("rating") ? -1 : 1;
        }

        return new Document(col1, dir1).append(col2, dir2);
    }
}
