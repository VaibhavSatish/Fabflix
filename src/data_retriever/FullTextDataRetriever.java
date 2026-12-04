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

/**
 * Full-text search and autocomplete on movie titles.
 *
 * <p>Every word in the query is treated as a prefix, and a movie matches only if its title has a
 * word starting with each of them. "good u" matches "The Good, The Bad and The Ugly" and
 * "Goodbye Uncle Tom".
 *
 * <p>MongoDB's text index ($text) only matches whole stemmed words, so it can't do prefix
 * matching. This class instead matches the start of each title word with a case-insensitive
 * regex on {@code title}, which scans the collection rather than using the text index.
 */
public class FullTextDataRetriever {
    private static final String COLLECTION_NAME = "movies";

    private static final int SUGGEST_LIMIT   = 10;
    private static final int MAX_TOKENS      = 10;   // ignore anything past the first 10 words
    private static final int MAX_QUERY_CHARS = 100;  // ignore anything past the first 100 characters

    /**
     * Movie List Page results for a query.
     *
     * @param query the raw search text; a blank query returns an empty list
     * @param sort  "rating" (default), "title" or "year"
     * @param order "asc" or "desc"; null uses the default for the chosen sort
     * @param page  1-based page number
     * @param limit results per page
     * @return documents with movie_id, movie_title, movie_year, movie_director, movie_rating,
     *         movie_genres and movie_stars (genres and stars are ", "-joined strings)
     */
    public static ArrayList<Document> RetrieveFullTextSearchData(String query, String sort, String order,
                                                                 int page, int limit) {
        ArrayList<Document> movies = new ArrayList<>();
        List<String> tokens = tokenize(query);
        if (tokens.isEmpty()) {
            return movies;
        }

        List<Document> pipeline = Arrays.asList(
                new Document("$match", buildMatch(tokens)),
                new Document("$sort", buildSort(sort, order)),
                new Document("$skip", (page - 1) * limit),
                new Document("$limit", limit)
        );

        List<Document> rawDocs;
        long dbStart = System.nanoTime();
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            rawDocs = db.getCollection(COLLECTION_NAME).aggregate(pipeline).into(new ArrayList<>());
        } finally {
            TimingLogger.addDbTime(System.nanoTime() - dbStart);
        }

        for (Document doc : rawDocs) {
            movies.add(toMovieDocument(doc));
        }
        return movies;
    }

    /**
     * Autocomplete suggestions for a query: the top 10 matching movies.
     *
     * @return documents with movie_id and movie_title
     */
    public static ArrayList<Document> RetrieveFullTextSuggestionData(String query) {
        ArrayList<Document> suggestions = new ArrayList<>();
        List<String> tokens = tokenize(query);
        if (tokens.isEmpty()) {
            return suggestions;
        }

        List<Document> pipeline = Arrays.asList(
                new Document("$match", buildMatch(tokens)),
                new Document("$sort", buildSort(null, null)),
                new Document("$limit", SUGGEST_LIMIT),
                new Document("$project", new Document("title", 1))
        );

        List<Document> rawDocs;
        long dbStart = System.nanoTime();
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            rawDocs = db.getCollection(COLLECTION_NAME).aggregate(pipeline).into(new ArrayList<>());
        } finally {
            TimingLogger.addDbTime(System.nanoTime() - dbStart);
        }

        for (Document doc : rawDocs) {
            suggestions.add(new Document("movie_id", doc.getString("_id"))
                    .append("movie_title", doc.getString("title")));
        }
        return suggestions;
    }

    // -------------------------------------------------------------------------
    // Query building
    // -------------------------------------------------------------------------

    /**
     * Splits the query into words. Anything that isn't a letter or digit is a separator, so
     * "good, u" gives ["good", "u"]. Because tokens contain only letters and digits, they are
     * safe to put straight into a regular expression.
     */
    private static List<String> tokenize(String query) {
        List<String> tokens = new ArrayList<>();
        if (query == null) {
            return tokens;
        }

        String q = query.length() > MAX_QUERY_CHARS ? query.substring(0, MAX_QUERY_CHARS) : query;
        for (String token : q.trim().split("[^\\p{L}\\p{N}]+")) {
            if (token.isEmpty()) {
                continue;
            }
            tokens.add(token);
            if (tokens.size() == MAX_TOKENS) {
                break;
            }
        }
        return tokens;
    }

    /**
     * AND of one case-insensitive "a word in the title starts with this token" condition per
     * token. A word start is the beginning of the title or any character that isn't a letter or digit.
     */
    private static Document buildMatch(List<String> tokens) {
        List<Document> conditions = new ArrayList<>();
        for (String token : tokens) {
            conditions.add(new Document("title",
                    new Document("$regex", "(?:^|[^\\p{L}\\p{N}])" + token).append("$options", "i")));
        }
        return new Document("$and", conditions);
    }

    /** Sorts by rating (highest first, unrated last) unless asked otherwise; ties break by title. */
    private static Document buildSort(String sort, String order) {
        String field;
        int defaultDirection;
        switch (sort == null ? "rating" : sort.toLowerCase()) {
            case "title": field = "title";  defaultDirection = 1;  break;
            case "year":  field = "year";   defaultDirection = -1; break;
            default:      field = "rating"; defaultDirection = -1; break;
        }

        int direction = defaultDirection;
        if ("asc".equalsIgnoreCase(order))  direction = 1;
        if ("desc".equalsIgnoreCase(order)) direction = -1;

        Document sortSpec = new Document(field, direction);
        if (!field.equals("title")) {
            sortSpec.append("title", 1);
        }
        return sortSpec.append("_id", 1);
    }

    // -------------------------------------------------------------------------
    // Result shaping
    // -------------------------------------------------------------------------

    /** Movie List Page row, using the field names the main page already reads from api/movies. */
    private static Document toMovieDocument(Document movie) {
        List<String> genres = movie.getList("genres", String.class);
        List<Document> stars = movie.getList("stars", Document.class);

        List<String> starNames = new ArrayList<>();
        if (stars != null) {
            for (Document star : stars) {
                String name = star.getString("name");
                if (name != null) {
                    starNames.add(name);
                }
            }
        }

        return new Document("movie_id", movie.getString("_id"))
                .append("movie_title",    movie.getString("title"))
                .append("movie_year",     movie.get("year"))
                .append("movie_director", movie.getString("director"))
                .append("movie_rating",   movie.get("rating"))
                .append("movie_genres",   genres == null ? "" : String.join(", ", genres))
                .append("movie_stars",    String.join(", ", starNames));
    }
}