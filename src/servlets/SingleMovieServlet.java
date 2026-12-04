package servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import data_retriever.SingleMovieDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.bson.Document;
import utils.TimingLogger;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;

@WebServlet(name = "servlets.SingleMovieServlet", urlPatterns = "/api/movie")
public class SingleMovieServlet extends HttpServlet {

    private static final long serialVersionUID = 2L;

    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        long startTime = System.nanoTime();
        TimingLogger.reset();

        response.setContentType("application/json");

        String id = request.getParameter("id");

        request.getServletContext().log("getting id: " + id);

        PrintWriter out = response.getWriter();
        String starNames = null;
        String starIDs = null;
        String genres = null;
        String movieTitle = null;
        Integer movieYear = null;
        String movieDirector = null;
        Double movieRating = null;

        try {
            Document singleMovieDocument = SingleMovieDataRetriever.retrieveSingleMovie(id);
            if (singleMovieDocument != null) {
                List<Document> starDocuments = singleMovieDocument.getList("stars", Document.class);
                List<String> genreList = singleMovieDocument.getList("genres", String.class);
                genres = (genreList != null) ? String.join(", ", genreList) : "";

                StringBuilder starNamesBuilder = new StringBuilder();
                StringBuilder starIDsBuilder   = new StringBuilder();
                if (starDocuments != null) {
                    for (Document starDocument : starDocuments) {
                        if (starNamesBuilder.length() > 0) {
                            starNamesBuilder.append(", ");
                            starIDsBuilder.append(", ");
                        }
                        starNamesBuilder.append(starDocument.getString("name"));
                        // Stars embedded in movies use "id" (not "_id") per schema
                        starIDsBuilder.append(starDocument.getString("id"));
                    }
                }
                starNames = starNamesBuilder.toString();
                starIDs   = starIDsBuilder.toString();
                movieTitle    = singleMovieDocument.getString("title");
                movieYear     = singleMovieDocument.getInteger("year");
                movieDirector = singleMovieDocument.getString("director");
                movieRating   = singleMovieDocument.getDouble("rating");
            }

            JsonArray jsonArray = new JsonArray();

            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("genre",          genres);
            jsonObject.addProperty("stars_names",    starNames);
            jsonObject.addProperty("stars_ids",      starIDs);
            jsonObject.addProperty("movie_title",    movieTitle);
            jsonObject.addProperty("movie_year",     movieYear);
            jsonObject.addProperty("movie_director", movieDirector);
            jsonObject.addProperty("movie_rating",   movieRating);

            jsonArray.add(jsonObject);

            out.write(jsonArray.toString());
            response.setStatus(200);

        } catch (Exception e) {
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("errorMessage", e.getMessage());
            out.write(jsonObject.toString());

            request.getServletContext().log("Error:", e);
            response.setStatus(500);
        } finally {
            out.close();
            long endTime = System.nanoTime();
            TimingLogger.log(endTime - startTime, TimingLogger.getDbTime());
        }
    }
}
