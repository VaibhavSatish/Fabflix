package servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import data_retriever.MoviesDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.bson.Document;
import utils.TimingLogger;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
// This is the code freeze for Project5MongoDBCode
@WebServlet(name = "servlets.MoviesServlet", urlPatterns = "/api/movies")
public class MoviesServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        long startTime = System.nanoTime();
        TimingLogger.reset();

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        HttpSession session = request.getSession();
        String queryString = request.getQueryString();

        if (queryString != null && !queryString.trim().isEmpty()) {
            session.setAttribute("lastMovieListState", queryString);
        } else {
            session.setAttribute("lastMovieListState", "");
        }

        String genreName = request.getParameter("genre");
        String startingTitleName = request.getParameter("starting");
        String titleName = request.getParameter("title");
        if (titleName == null || titleName.trim().isEmpty()) {
            titleName = request.getParameter("titleName");
        }
        String year = request.getParameter("year");
        String directorName = request.getParameter("director");
        if (directorName == null || directorName.trim().isEmpty()) {
            directorName = request.getParameter("directorName");
        }
        String starName = request.getParameter("star");
        if (starName == null || starName.trim().isEmpty()) {
            starName = request.getParameter("starName");
        }
        String filter = request.getParameter("filter");
        String pageParam = request.getParameter("page");

        // Pagination (default: page 1, 25 items per page)
        int page = 1;
        if (pageParam != null) {
            try {
                page = Math.max(1, Integer.parseInt(pageParam));
            } catch (NumberFormatException ignored) {}
        }
        String limitParam = request.getParameter("limit");
        int limit = 25;
        if (limitParam != null) {
            try {
                int parsedLimit = Integer.parseInt(limitParam);
                if (parsedLimit == 10 || parsedLimit == 25 || parsedLimit == 50 || parsedLimit == 100) {
                    limit = parsedLimit;
                }
            } catch (NumberFormatException ignored) {}
        }
        int offset = (page - 1) * limit;

        // Sort parameters
        String firstSort  = request.getParameter("firstSort");
        String firstOrder = request.getParameter("firstOrder");
        String secondSort  = request.getParameter("secondSort");
        String secondOrder = request.getParameter("secondOrder");

        PrintWriter out = response.getWriter();

        try {
            List<Document> movieDocs = MoviesDataRetriever.retrieveMovies(
                    genreName, startingTitleName, titleName, year, directorName, starName,
                    filter, firstSort, firstOrder, secondSort, secondOrder, limit, offset);

            JsonArray jsonArray = new JsonArray();

            for (Document doc : movieDocs) {
                JsonObject jsonObject = new JsonObject();
                jsonObject.addProperty("movie_id",       doc.getString("_id"));
                jsonObject.addProperty("movie_title",    doc.getString("title"));
                jsonObject.addProperty("movie_year",     doc.getInteger("year") != null
                                                             ? String.valueOf(doc.getInteger("year")) : null);
                jsonObject.addProperty("movie_director", doc.getString("director"));

                // Genres: first 3 from the array, joined by ", "
                List<String> genreList = doc.getList("genres", String.class);
                String genresStr = "";
                if (genreList != null && !genreList.isEmpty()) {
                    genresStr = String.join(", ",
                            genreList.subList(0, Math.min(3, genreList.size())));
                }
                jsonObject.addProperty("movie_genres", genresStr);

                // Stars: top 3, comma-separated name and id strings
                List<Document> starList = doc.getList("stars", Document.class);
                StringBuilder starNames = new StringBuilder();
                StringBuilder starIds   = new StringBuilder();
                if (starList != null) {
                    int count = 0;
                    for (Document star : starList) {
                        if (star == null) continue;
                        String sName = star.getString("name");
                        String sId = star.getString("id");
                        if (sName == null || sId == null) continue;
                        if (count >= 3) break;
                        if (count > 0) {
                            starNames.append(", ");
                            starIds.append(", ");
                        }
                        starNames.append(sName);
                        starIds.append(sId);
                        count++;
                    }
                }
                jsonObject.addProperty("movie_stars", starNames.toString());
                jsonObject.addProperty("star_ids",    starIds.toString());

                // Rating: null → "N/A"
                Object ratingObj = doc.get("rating");
                String ratingStr = "N/A";
                if (ratingObj != null) {
                    ratingStr = ratingObj.toString();
                }
                jsonObject.addProperty("movie_rating", ratingStr);

                jsonArray.add(jsonObject);
            }

            request.getServletContext().log("getting " + jsonArray.size() + " results");

            out.write(jsonArray.toString());
            response.setStatus(200);

        } catch (Exception e) {
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("errorMessage", e.getMessage());
            out.write(jsonObject.toString());
            response.setStatus(500);
        } finally {
            out.close();
            long endTime = System.nanoTime();
            TimingLogger.log(endTime - startTime, TimingLogger.getDbTime());
        }
    }
}
