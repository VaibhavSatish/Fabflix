// This annotation maps this Java Servlet Class to a URL
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import utils.TimingLogger;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import javax.sql.DataSource;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
@WebServlet(name = "SingleMovieServlet", urlPatterns = "/api/movie")
public class SingleMovieServlet extends HttpServlet {

    private static final long serialVersionUID = 2L;

    // Create a dataSource which registered in web.xml
    private DataSource dataSource;

    public void init(ServletConfig config) {
        try {
            dataSource = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            e.printStackTrace();
        }
    }

    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        long tsStart = System.nanoTime();
        TimingLogger.reset();

        response.setContentType("application/json"); // Response mime type

        // Retrieve parameter id from url request.
        String id = request.getParameter("id");

        // The log message can be found in localhost log
        request.getServletContext().log("getting id: " + id);

        // Output stream to STDOUT
        PrintWriter out = response.getWriter();

        // Get a connection from dataSource and let resource manager close the connection after usage.
        try (Connection conn = dataSource.getConnection()) {
            // Get a connection from dataSource

            // Stars are collected in their own subquery so the genre join can't repeat them,
            // and sorted by how many movies each star has been in (ties alphabetical).
            String query = """
            SELECT m.title, m.year, m.director, r.rating,
                    GROUP_CONCAT(DISTINCT g.name ORDER BY g.name SEPARATOR ', ') AS genres,
                    st.stars_names,
                    st.stars_ids
            FROM movies m
            LEFT JOIN genres_in_movies gm ON m.id = gm.movie_id
            LEFT JOIN genres g ON gm.genre_id = g.id
            LEFT JOIN (
                SELECT sm.movie_id,
                       GROUP_CONCAT(s.name ORDER BY sc.movie_count DESC, s.name ASC, s.id ASC SEPARATOR ', ') AS stars_names,
                       GROUP_CONCAT(s.id ORDER BY sc.movie_count DESC, s.name ASC, s.id ASC SEPARATOR ', ') AS stars_ids
                FROM stars_in_movies sm
                JOIN stars s ON s.id = sm.star_id
                JOIN (SELECT star_id, COUNT(*) AS movie_count
                      FROM stars_in_movies
                      GROUP BY star_id) sc ON sc.star_id = s.id
                WHERE sm.movie_id = ?
                GROUP BY sm.movie_id
            ) st ON st.movie_id = m.id
            LEFT JOIN ratings r ON m.id = r.movie_id
            WHERE m.id = ?
            GROUP BY m.id, m.title, m.year, m.director, r.rating, st.stars_names, st.stars_ids
            """;

            // Declare our statement
            PreparedStatement statement = conn.prepareStatement(query);

            // Set the parameter represented by "?" in the query to the id we get from url,
            // num 1 indicates the first "?" in the query
            // num 2 indicates the second "?" in the query
            statement.setString(1, id);
            statement.setString(2, id);

            // Perform the query
            long dbStart = System.nanoTime();
            ResultSet rs = statement.executeQuery();
            TimingLogger.addDbTime(System.nanoTime() - dbStart);

            JsonArray jsonArray = new JsonArray();

            // Iterate through each row of rs
            while (rs.next()) {

                String genre = rs.getString("genres");
                String starName = rs.getString("stars_names");
                String starIds = rs.getString("stars_ids");
                String movieTitle = rs.getString("title");
                String movieYear = rs.getString("year");
                String movieDirector = rs.getString("director");
                String movieRating = rs.getString("rating");

                if (movieRating == null) {
                    movieRating = "N/A";
                }

                // Create a JsonObject based on the data we retrieve from rs

                JsonObject jsonObject = new JsonObject();
                jsonObject.addProperty("genre", genre);
                jsonObject.addProperty("stars_names", starName);
                jsonObject.addProperty("stars_ids", starIds);
                jsonObject.addProperty("movie_title", movieTitle);
                jsonObject.addProperty("movie_year", movieYear);
                jsonObject.addProperty("movie_director", movieDirector);
                jsonObject.addProperty("movie_rating", movieRating);

                jsonArray.add(jsonObject);
            }
            rs.close();
            statement.close();

            // Write JSON string to output
            out.write(jsonArray.toString());
            // Set response status to 200 (OK)
            response.setStatus(200);

        } catch (Exception e) {
            // Write error message JSON object to output
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("errorMessage", e.getMessage());
            out.write(jsonObject.toString());

            // Log error to localhost log
            request.getServletContext().log("Error:", e);
            // Set response status to 500 (Internal Server Error)
            response.setStatus(500);
        } finally {
            out.close();
            TimingLogger.log(System.nanoTime() - tsStart, TimingLogger.getDbTime());
        }

        // Always remember to close db connection after usage. Here it's done by try-with-resources

    }

}