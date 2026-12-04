package servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import data_retriever.SingleStarDataRetriever;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.bson.Document;
import utils.TimingLogger;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;

@WebServlet(name = "servlets.SingleStarServlet", urlPatterns = "/api/star")
public class SingleStarServlet extends HttpServlet {

    private static final long serialVersionUID = 2L;

    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        long startTime = System.nanoTime();
        TimingLogger.reset();

        response.setContentType("application/json");

        String id = request.getParameter("id");

        request.getServletContext().log("getting id: " + id);

        PrintWriter out = response.getWriter();
        String starName = null;
        Integer birthYear = null;
        String movieTitles = null;
        String movieIDs = null;

        try {
            Document singleStarDocument = SingleStarDataRetriever.retrieveSingleStarData(id);
            if (singleStarDocument != null) {
                List<Document> moviesDocuments = singleStarDocument.getList("movies", Document.class);
                StringBuilder movieTitleBuilder = new StringBuilder();
                StringBuilder movieIDsBuilder   = new StringBuilder();
                if (moviesDocuments != null) {
                    for (Document movieDocument : moviesDocuments) {
                        if (!movieTitleBuilder.isEmpty()) {
                            movieTitleBuilder.append("|");
                            movieIDsBuilder.append("|");
                        }
                        movieTitleBuilder.append(movieDocument.getString("title"));
                        movieIDsBuilder.append(movieDocument.getString("id"));
                    }
                }
                movieTitles = movieTitleBuilder.toString();
                movieIDs    = movieIDsBuilder.toString();
                starName  = singleStarDocument.getString("name");
                birthYear = singleStarDocument.getInteger("birthYear");
            }

            JsonArray jsonArray = new JsonArray();

            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("star_name",    starName);
            jsonObject.addProperty("birth_year",   birthYear);
            jsonObject.addProperty("movie_titles", movieTitles);
            jsonObject.addProperty("movie_ids",    movieIDs);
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
