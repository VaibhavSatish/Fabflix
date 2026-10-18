import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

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
import java.sql.Statement;


// Declaring a WebServlet called MovieServlet, which maps to url "/api/movies"
@WebServlet(name = "MoviesServlet", urlPatterns = "/api/movies")
public class MoviesServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    private DataSource dataSource;

    public void init(ServletConfig config) {
        try {
            dataSource = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            e.printStackTrace();
        }
    }

    /**
     * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
     */
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {

        response.setContentType("application/json"); // Response mime type

        String genreName = request.getParameter("genre");
        String pageParam = request.getParameter("page");

        // Output stream to STDOUT
        PrintWriter out = response.getWriter();

        // Get a connection from dataSource and let resource manager close the connection after usage.
        try (Connection conn = dataSource.getConnection()) {

            // Declare our statement

            String query;
            if (genreName != null) {
                query = """
                        WITH filtered_movies AS (
                            SELECT m.id, m.title, m.year, m.director, r.rating
                            FROM movies m
                            JOIN ratings r ON m.id = r.movie_id
                            JOIN genres_in_movies gim ON m.id = gim.movie_id
                            JOIN genres g ON g.id = gim.genre_id
                            WHERE g.name = ?
                            ORDER BY r.rating DESC, m.title ASC
                            LIMIT ? OFFSET ?
                        )
                        SELECT 
                          fm.id,
                          fm.title,
                          fm.year,
                          fm.director,
                          SUBSTRING_INDEX(GROUP_CONCAT(DISTINCT g.name SEPARATOR ', '), ', ', 3) AS genres,
                          SUBSTRING_INDEX(GROUP_CONCAT(DISTINCT s.name SEPARATOR ', '), ', ', 3) AS stars,
                          fm.rating
                        FROM filtered_movies fm
                        LEFT JOIN genres_in_movies gim ON fm.id = gim.movie_id
                        LEFT JOIN genres g ON gim.genre_id = g.id
                        LEFT JOIN stars_in_movies sim ON sim.movie_id = fm.id
                        LEFT JOIN stars s ON sim.star_id = s.id
                        GROUP BY fm.id, fm.title, fm.year, fm.director, fm.rating
                        ORDER BY fm.rating DESC, fm.title ASC;
                        """;

            }
            else {
                 query =        """
                                WITH top_20_movies AS (
                                    SELECT m.id, m.title, m.year, m.director, r.rating
                                    FROM movies m
                                    JOIN ratings r ON m.id = r.movie_id
                                    ORDER BY r.rating DESC
                                    LIMIT 20
                                )
                                
                                SELECT
                                  tm.id,
                                  tm.title,
                                  tm.year,
                                  tm.director,
                                  SUBSTRING_INDEX(GROUP_CONCAT(DISTINCT g.name SEPARATOR ', '), ', ', 3) AS genres,
                                  SUBSTRING_INDEX(GROUP_CONCAT(DISTINCT s.name SEPARATOR ', '), ', ', 3) AS stars,
                                  tm.rating
                                  FROM top_20_movies tm
                                  LEFT JOIN genres_in_movies gim ON tm.id = gim.movie_id
                                  LEFT JOIN genres g ON gim.genre_id = g.id
                                  LEFT JOIN stars_in_movies sim ON sim.movie_id = tm.id
                                  LEFT JOIN stars s ON sim.star_id = s.id
                                  GROUP BY tm.id, tm.title, tm.year, tm.director, tm.rating
                                  ORDER BY tm.rating DESC;
                                """;
            }
            // Perform the query
            PreparedStatement statement = conn.prepareStatement(query);
            if (genreName != null) {
                statement.setString(1, genreName);
            }
            if (pageParam != null) {


                int page = Integer.parseInt(pageParam);
                if (page < 1) {
                    page = 1;
                }

                int limit = 20;
                int offset = (page - 1) * limit;
                statement.setInt(2, limit);
                statement.setInt(3, offset);
            }


            ResultSet rs = statement.executeQuery();

            JsonArray jsonArray = new JsonArray();

            // Iterate through each row of rs
            while (rs.next()) {
                String movie_id = rs.getString("id");
                String movie_title = rs.getString("title");
                String movie_year = rs.getString("year");
                String movie_director = rs.getString("director");
                String movie_genres = rs.getString("genres");
                String movie_stars = rs.getString("stars");
                String movie_rating = rs.getString("rating");

                // Create a JsonObject based on the data we retrieve from rs
                JsonObject jsonObject = new JsonObject();
                jsonObject.addProperty("movie_id", movie_id);
                jsonObject.addProperty("movie_title", movie_title);
                jsonObject.addProperty("movie_year", movie_year);
                jsonObject.addProperty("movie_director", movie_director);
                jsonObject.addProperty("movie_genres", movie_genres);
                jsonObject.addProperty("movie_stars", movie_stars);
                jsonObject.addProperty("movie_rating", movie_rating);


                jsonArray.add(jsonObject);
            }
            rs.close();
            statement.close();

            // Log to localhost log
            request.getServletContext().log("getting " + jsonArray.size() + " results");

            // Write JSON string to output
            out.write(jsonArray.toString());
            // Set response status to 200 (OK)
            response.setStatus(200);

        } catch (Exception e) {

            // Write error message JSON object to output
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("errorMessage", e.getMessage());
            out.write(jsonObject.toString());

            // Set response status to 500 (Internal Server Error)
            response.setStatus(500);
        } finally {
            out.close();
        }

        // Always remember to close db connection after usage. Here it's done by try-with-resources

    }
}