package servlets;

import com.mongodb.MongoException;
import data_retriever.FullTextDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;
import utils.TimingLogger;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * HTTP endpoint for full-text search and autocomplete on movie titles.
 * The MongoDB work lives in {@link FullTextDataRetriever}.
 *
 * <h3>Request</h3>
 * {@code GET api/fulltext-search?query=good u}
 * <ul>
 *   <li>{@code query}  – the search text (required; a blank query returns [])</li>
 *   <li>{@code mode}   – {@code search} (default) for the Movie List Page, or {@code suggest} for
 *                        autocomplete (top 10, only movie_id and movie_title)</li>
 *   <li>{@code page}   – search mode only, 1-based (default 1)</li>
 *   <li>{@code limit}  – search mode only, results per page (default 25, max 100)</li>
 *   <li>{@code sort}   – search mode only: {@code rating} (default), {@code title} or {@code year}</li>
 *   <li>{@code order}  – {@code asc} or {@code desc} (defaults depend on {@code sort})</li>
 * </ul>
 *
 * <h3>Response</h3>
 * A JSON array. Search mode returns {@code movie_id, movie_title, movie_year, movie_director,
 * movie_rating, movie_genres, movie_stars}; suggest mode returns {@code movie_id, movie_title}.
 */
@WebServlet(name = "FullTextSearchServlet", urlPatterns = "/api/fulltext-search")
public class FullTextSearchServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    private static final int DEFAULT_LIMIT = 25;
    private static final int MAX_LIMIT     = 100;

    // RELAXED mode writes plain numbers (1999, 8.4) instead of {"$numberInt": ...}
    private static final JsonWriterSettings JSON =
            JsonWriterSettings.builder().outputMode(JsonMode.RELAXED).build();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        long startTime = System.nanoTime();
        TimingLogger.reset();

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        PrintWriter out = response.getWriter();

        String query = request.getParameter("query");
        boolean suggest = "suggest".equalsIgnoreCase(request.getParameter("mode"));

        try {
            ArrayList<Document> results;
            if (suggest) {
                results = FullTextDataRetriever.RetrieveFullTextSuggestionData(query);
            } else {
                int limit = parseIntParam(request.getParameter("limit"), DEFAULT_LIMIT, 1, MAX_LIMIT);
                int page  = parseIntParam(request.getParameter("page"), 1, 1, Integer.MAX_VALUE / MAX_LIMIT);
                results = FullTextDataRetriever.RetrieveFullTextSearchData(
                        query, request.getParameter("sort"), request.getParameter("order"), page, limit);
            }
            out.write(toJsonArray(results));

        } catch (MongoException e) {
            getServletContext().log("FullTextSearchServlet: MongoDB error", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            out.write(new Document("error", "Search is unavailable right now.").toJson());
        } finally {
            long endTime = System.nanoTime();
            TimingLogger.log(endTime - startTime, TimingLogger.getDbTime());
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------
    private static String toJsonArray(List<Document> documents) {
        List<String> items = new ArrayList<>(documents.size());
        for (Document doc : documents) {
            items.add(doc.toJson(JSON));
        }
        return "[" + String.join(",", items) + "]";
    }

    private static int parseIntParam(String value, int defaultValue, int min, int max) {
        if (value == null) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}