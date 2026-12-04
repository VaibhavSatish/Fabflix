package servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import data_retriever.GenresDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import utils.TimingLogger;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;
import java.util.List;

@WebServlet(name = "servlets.GenresServlet", urlPatterns = "/api/genres")
public class GenresServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        long startTime = System.nanoTime();
        TimingLogger.reset();

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        try (PrintWriter out = response.getWriter()) {
            try {
                List<String> genres = GenresDataRetriever.RetrieveGenreData();
                JsonArray jsonArray = new JsonArray();

                if (genres != null) {
                    for (String genre : genres) {
                        if (genre != null) {
                            jsonArray.add(genre);
                        }
                    }
                }

                request.getServletContext().log("Getting " + jsonArray.size() + " genre results");

                response.setStatus(HttpServletResponse.SC_OK);
                out.write(jsonArray.toString());

            } catch (Exception e) {
                request.getServletContext().log("Error retrieving genres", e);

                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                JsonObject jsonObject = new JsonObject();
                jsonObject.addProperty("errorMessage", e.getMessage());
                out.write(jsonObject.toString());
            }
        } finally {
            long endTime = System.nanoTime();
            TimingLogger.log(endTime - startTime, TimingLogger.getDbTime());
        }
    }
}
