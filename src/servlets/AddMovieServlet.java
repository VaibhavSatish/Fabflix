package servlets;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Types;

@WebServlet(name = "servlets.AddMovieServlet", urlPatterns = "/api/dashboard/movie")
public class AddMovieServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    private DataSource dataSource;
    private final Gson gson = new Gson();

    @Override
    public void init(ServletConfig config) throws ServletException {
        super.init(config);
        try {
            dataSource = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            throw new ServletException("Failed to lookup JDBC DataSource", e);
        }
    }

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

        try (Connection conn = dataSource.getConnection();
             CallableStatement statement = conn.prepareCall("{CALL add_movie(?, ?, ?, ?, ?, ?, ?)}")) {
            statement.setString(1, title);
            statement.setInt(2, year);
            statement.setString(3, director);
            statement.setString(4, starName);
            statement.setString(5, genreName);

            if (rating != null) {
                statement.setFloat(6, rating);
            } else {
                statement.setNull(6, Types.FLOAT);
            }

            statement.registerOutParameter(7, Types.VARCHAR);
            statement.execute();

            String message = statement.getString(7);
            int code = (message != null && message.startsWith("Movie added")) ? 0 : 1;
            sendJson(response, HttpServletResponse.SC_OK, code, message);
        } catch (Exception e) {
            getServletContext().log("Add movie error", e);
            sendJson(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, -1,
                    "Failed to add movie. Make sure stored-procedure.sql has been run on moviedb.");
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