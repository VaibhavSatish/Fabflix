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
import java.util.ArrayList;
import java.util.List;

@WebServlet(name = "MoviesServlet", urlPatterns = "/api/movies")
public class MoviesServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    private DataSource dataSource;

    @Override
    public void init(ServletConfig config) {
        try {
            dataSource = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String genreName = request.getParameter("genre");
        String startingTitleName = request.getParameter("starting");
        String titleName = request.getParameter("title");
        String year = request.getParameter("year");
        String directorName = request.getParameter("director");
        String starName = request.getParameter("starName");
        String pageParam = request.getParameter("page");

        // Set pagination (default to page 1, 20 items per page)
        int page = 1;
        if (pageParam != null) {
            try {
                page = Math.max(1, Integer.parseInt(pageParam));
            } catch (NumberFormatException ignored) {}
        }
        int limit = 20;
        int offset = (page - 1) * limit;

        PrintWriter out = response.getWriter();

        try (Connection conn = dataSource.getConnection()) {

            StringBuilder queryBuilder = new StringBuilder();
            List<Object> queryParams = new ArrayList<>();

            boolean isSearchQuery = (titleName != null && !titleName.trim().isEmpty())
                    || (year != null && !year.trim().isEmpty())
                    || (directorName != null && !directorName.trim().isEmpty())
                    || (starName != null && !starName.trim().isEmpty());

            if (isSearchQuery) {
                queryBuilder.append("""
                    WITH filtered_movies AS (
                        SELECT DISTINCT m.id, m.title, m.year, m.director, r.rating
                        FROM movies m
                        LEFT JOIN ratings r ON m.id = r.movie_id
                    """);

                if (starName != null && !starName.trim().isEmpty()) {
                    queryBuilder.append(" JOIN stars_in_movies sm ON m.id = sm.movie_id ");
                    queryBuilder.append(" JOIN stars s ON sm.star_id = s.id ");
                }

                queryBuilder.append(" WHERE 1=1 ");

                // Substring match using LIKE %...%
                if (titleName != null && !titleName.trim().isEmpty()) {
                    queryBuilder.append(" AND m.title LIKE ? ");
                    queryParams.add("%" + titleName.trim() + "%");
                }

                // Exact match for year
                if (year != null && !year.trim().isEmpty()) {
                    queryBuilder.append(" AND m.year = ? ");
                    queryParams.add(Integer.parseInt(year.trim()));
                }

                // Substring match using LIKE %...%
                if (directorName != null && !directorName.trim().isEmpty()) {
                    queryBuilder.append(" AND m.director LIKE ? ");
                    queryParams.add("%" + directorName.trim() + "%");
                }

                // Substring match using LIKE %...%
                if (starName != null && !starName.trim().isEmpty()) {
                    queryBuilder.append(" AND s.name LIKE ? ");
                    queryParams.add("%" + starName.trim() + "%");
                }

            } else if (genreName != null && !genreName.trim().isEmpty()) {
                queryBuilder.append("""
                    WITH filtered_movies AS (
                        SELECT DISTINCT m.id, m.title, m.year, m.director, r.rating
                        FROM movies m
                        LEFT JOIN ratings r ON m.id = r.movie_id
                        JOIN genres_in_movies gim ON m.id = gim.movie_id
                        JOIN genres g ON g.id = gim.genre_id
                        WHERE g.name = ?
                    """);
                queryParams.add(genreName.trim());

            } else if (startingTitleName != null && !startingTitleName.trim().isEmpty()) {
                queryBuilder.append("""
                    WITH filtered_movies AS (
                        SELECT DISTINCT m.id, m.title, m.year, m.director, r.rating
                        FROM movies m
                        LEFT JOIN ratings r ON m.id = r.movie_id
                        WHERE m.title LIKE ?
                    """);
                queryParams.add(startingTitleName.trim() + "%");

            } else {
                queryBuilder.append("""
                    WITH filtered_movies AS (
                        SELECT m.id, m.title, m.year, m.director, r.rating
                        FROM movies m
                        LEFT JOIN ratings r ON m.id = r.movie_id
                    """);
            }

            // Append ordering and limit/offset for the CTE
            queryBuilder.append("""
                ORDER BY r.rating DESC, m.title ASC
                LIMIT ? OFFSET ?
                )
                SELECT
                  fm.id,
                  fm.title,
                  fm.year,
                  fm.director,
                  SUBSTRING_INDEX(GROUP_CONCAT(DISTINCT g.name ORDER BY g.name SEPARATOR ', '), ', ', 3) AS genres,
                  st.stars,
                  st.star_ids,
                  fm.rating
                FROM filtered_movies fm
                LEFT JOIN genres_in_movies gim ON fm.id = gim.movie_id
                LEFT JOIN genres g ON gim.genre_id = g.id
                LEFT JOIN (
                    SELECT sim.movie_id,
                           SUBSTRING_INDEX(GROUP_CONCAT(s.name ORDER BY sc.movie_count DESC, s.name ASC, s.id ASC SEPARATOR ', '), ', ', 3) AS stars,
                           SUBSTRING_INDEX(GROUP_CONCAT(s.id ORDER BY sc.movie_count DESC, s.name ASC, s.id ASC SEPARATOR ', '), ', ', 3) AS star_ids
                    FROM filtered_movies fm2
                    JOIN stars_in_movies sim ON sim.movie_id = fm2.id
                    JOIN stars s ON s.id = sim.star_id
                    JOIN (SELECT star_id, COUNT(*) AS movie_count
                          FROM stars_in_movies
                          GROUP BY star_id) sc ON sc.star_id = s.id
                    GROUP BY sim.movie_id
                ) st ON st.movie_id = fm.id
                GROUP BY fm.id, fm.title, fm.year, fm.director, fm.rating, st.stars, st.star_ids
                ORDER BY fm.rating DESC, fm.title ASC;
                """);

            queryParams.add(limit);
            queryParams.add(offset);

            // Prepare and set statement parameters dynamically
            PreparedStatement statement = conn.prepareStatement(queryBuilder.toString());
            for (int i = 0; i < queryParams.size(); i++) {
                Object param = queryParams.get(i);
                if (param instanceof Integer) {
                    statement.setInt(i + 1, (Integer) param);
                } else if (param instanceof String) {
                    statement.setString(i + 1, (String) param);
                }
            }

            ResultSet rs = statement.executeQuery();
            JsonArray jsonArray = new JsonArray();

            while (rs.next()) {
                JsonObject jsonObject = new JsonObject();
                jsonObject.addProperty("movie_id", rs.getString("id"));
                jsonObject.addProperty("movie_title", rs.getString("title"));
                jsonObject.addProperty("movie_year", rs.getString("year"));
                jsonObject.addProperty("movie_director", rs.getString("director"));
                jsonObject.addProperty("movie_genres", rs.getString("genres"));
                jsonObject.addProperty("movie_stars", rs.getString("stars"));
                jsonObject.addProperty("movie_star_ids", rs.getString("star_ids"));

                // null ratings are N/A
                String rating = rs.getString("rating");
                jsonObject.addProperty("movie_rating", rating == null ? "N/A" : rating);

                jsonArray.add(jsonObject);
            }

            rs.close();
            statement.close();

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
        }
    }
}