package servlets;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import data_retriever.AddMovieDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;

@WebServlet(name = "servlets.AddMovieServlet", urlPatterns = "/api/dashboard/movie")
public class AddMovieServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    private final Gson gson = new Gson();

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        HttpSession session = request.getSession(false);
        if (session == null || !Boolean.TRUE.equals(session.getAttribute("employee"))) {
            sendJson(response, HttpServletResponse.SC_UNAUTHORIZED, -1, "Employee login required.");
            return;
        }

        JsonObject payload;
        try (BufferedReader reader = request.getReader()) {
            payload = gson.fromJson(reader, JsonObject.class);
        } catch (JsonSyntaxException e) {
            sendJson(response, HttpServletResponse.SC_OK, -1, "Malformed JSON.");
            return;
        }

        String title = readTrimmed(payload, "title");
        String director = readTrimmed(payload, "director");
        String starName = readTrimmed(payload, "starName");
        String genreName = readTrimmed(payload, "genreName");
        String yearText = readTrimmed(payload, "year");
        String ratingText = readTrimmed(payload, "rating");

        if (title.isEmpty() || director.isEmpty() || starName.isEmpty()
                || genreName.isEmpty() || yearText.isEmpty()) {
            sendJson(response, HttpServletResponse.SC_OK, -1,
                    "Title, year, director, star name, and genre name are required.");
            return;
        }

        int year;
        try {
            year = Integer.parseInt(yearText);
        } catch (NumberFormatException e) {
            sendJson(response, HttpServletResponse.SC_OK, -1, "Year must be a number.");
            return;
        }

        Float rating = null;
        if (!ratingText.isEmpty()) {
            try {
                float parsedRating = Float.parseFloat(ratingText);
                if (Float.isNaN(parsedRating) || Float.isInfinite(parsedRating) || parsedRating < 0 || parsedRating > 10) {
                    sendJson(response, HttpServletResponse.SC_OK, -1, "Rating must be between 0 and 10.");
                    return;
                }
                rating = parsedRating;
            } catch (NumberFormatException e) {
                sendJson(response, HttpServletResponse.SC_OK, -1, "Rating must be a number.");
                return;
            }
        }

        try {
            String message = AddMovieDataRetriever.addMovie(title, year, director, starName, genreName, rating);
            int code = (message != null && message.startsWith("Movie added")) ? 0 : 1;
            sendJson(response, HttpServletResponse.SC_OK, code, message);
        } catch (Exception e) {
            getServletContext().log("Add movie error", e);
            sendJson(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, -1, "Failed to add movie.");
        }
    }

    private String readTrimmed(JsonObject payload, String key) {
        if (payload == null || !payload.has(key) || payload.get(key).isJsonNull()) {
            return "";
        }
        return payload.get(key).getAsString().trim();
    }

    private void sendJson(HttpServletResponse response, int httpStatus, int code, String message) throws IOException {
        response.setStatus(httpStatus);
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("code", code);
        jsonObject.addProperty("message", message);
        try (PrintWriter out = response.getWriter()) {
            out.write(jsonObject.toString());
        }
    }
}