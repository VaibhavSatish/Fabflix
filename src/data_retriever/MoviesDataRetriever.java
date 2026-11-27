package data_retriever;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.bson.conversions.Bson;
import utils.DatabaseUtils;
import utils.TimingLogger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static com.mongodb.client.model.Filters.*;

/**
 * Retrieves a paginated, filtered, and sorted list of movies from MongoDB.
 *
 * <p>The returned documents have the shape expected by MoviesServlet:
 * <pre>
 * {
 *   _id, title, year, director, rating,
 *   genres:  ["Action", "Comedy", ...],
 *   stars:   [ { id, name, birthYear }, ... ]
 * }
 * </pre>
 */
public class MoviesDataRetriever {

    private static final String MOVIES_COLLECTION = "movies";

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

        // ----------------------------------------------------------------
        // 1.  Build match conditions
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

            // ----------------------------------------------------------------
            // 2.  Live free-text filter
            // ----------------------------------------------------------------
            if (isNonEmpty(filter)) {
                for (String token : filter.trim().split("\\s+")) {
                    Pattern p = Pattern.compile(Pattern.quote(token), Pattern.CASE_INSENSITIVE);
                    matchConditions.add(or(
                            regex("title",      p),
                            regex("director",   p),
                            regex("genres",     p),
                            regex("stars.name", p),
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
        // 4.  Execute query with sort, skip, limit
        // ----------------------------------------------------------------
        Bson query = matchConditions.isEmpty()
                ? new Document()
                : (matchConditions.size() == 1 ? matchConditions.get(0) : and(matchConditions));

        List<Document> result = new ArrayList<>();
        long dbStart = System.nanoTime();
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            MongoCollection<Document> movies = db.getCollection(MOVIES_COLLECTION);
            movies.find(query)
                    .sort(sortDoc)
                    .skip(offset)
                    .limit(limit)
                    .into(result);
        } finally {
            TimingLogger.addDbTime(System.nanoTime() - dbStart);
        }
        return result;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static boolean isNonEmpty(String s) {
        return s != null && !s.trim().isEmpty();
    }

    /**
     * Returns a filter that matches documents where {@code field} starts with {@code token}.
     */
    private static Bson buildNumericFilter(String field, String token) {
        return new Document("$expr",
                new Document("$regexMatch", new Document()
                        .append("input", new Document("$toString",
                                new Document("$ifNull", Arrays.asList("$" + field, ""))))
                        .append("regex", "^" + Pattern.quote(token))));
    }

    /**
     * Builds a MongoDB sort document from user-supplied parameters.
     * Default: rating DESC, title ASC, _id ASC.
     * Always appends _id as a unique tie-breaker to prevent pagination duplicates.
     */
    private static Document buildSortDocument(
            String firstSort, String firstOrder,
            String secondSort, String secondOrder) {

        boolean hasFirst = isNonEmpty(firstSort) && isNonEmpty(firstOrder);

        if (!hasFirst) {
            return new Document("rating", -1).append("title", 1).append("_id", 1);
        }

        String col1 = "rating".equalsIgnoreCase(firstSort) ? "rating" : "title";
        int dir1 = "desc".equalsIgnoreCase(firstOrder) ? -1 : 1;

        boolean hasSecond = isNonEmpty(secondSort) && isNonEmpty(secondOrder);
        if (!hasSecond) {
            String col2 = col1.equals("title") ? "rating" : "title";
            int dir2 = col2.equals("rating") ? -1 : 1;
            return new Document(col1, dir1).append(col2, dir2).append("_id", 1);
        }

        String col2 = "title".equalsIgnoreCase(secondSort) ? "title" : "rating";
        int dir2 = "desc".equalsIgnoreCase(secondOrder) ? -1 : 1;

        // Tie-breaker
        if (col1.equals(col2)) {
            col2 = col1.equals("title") ? "rating" : "title";
            dir2 = col2.equals("rating") ? -1 : 1;
        }

        return new Document(col1, dir1).append(col2, dir2).append("_id", 1);
    }
}
