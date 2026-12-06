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
import jakarta.servlet.http.HttpSession;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
// This is a code freeze for Project5MySQLCode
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
        long tsStart = System.nanoTime();
        TimingLogger.reset();

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        HttpSession session = request.getSession();
        String queryString = request.getQueryString();

        if (queryString != null && !queryString.trim().isEmpty()) {
            session.setAttribute("lastMovieListState", queryString);
        } else {
            // If loaded without parameters, default to standard browsing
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

        // Set pagination (default to page 1, 25 items per page)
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

        // extract sorting parameters from request
        String firstSort = request.getParameter("firstSort");
        String firstOrder = request.getParameter("firstOrder");
        String secondSort = request.getParameter("secondSort");
        String secondOrder = request.getParameter("secondOrder");

        // sort movies so correct ones show up on each page
        String cteOrderBy = buildOrderByClause(firstSort, firstOrder, secondSort, secondOrder, "r", "m");
        // ensures movies and aggregated genres/stars returned in exact order
        String outerOrderBy = buildOrderByClause(firstSort, firstOrder, secondSort, secondOrder, "fm", "fm");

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
                    try {
                        queryBuilder.append(" AND m.year = ? ");
                        queryParams.add(Integer.parseInt(year.trim()));
                    } catch (NumberFormatException ignored) {}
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
                // WHERE 1=1 so the live filter can always append "AND ..."
                queryBuilder.append("""
                    WITH filtered_movies AS (
                        SELECT m.id, m.title, m.year, m.director, r.rating
                        FROM movies m
                        LEFT JOIN ratings r ON m.id = r.movie_id
                        WHERE 1=1
                    """);
            }

            // Live filter: every space-separated word must match
            // title, director, year, rating, a genre, or a star name.
            if (filter != null && !filter.trim().isEmpty()) {
                for (String token : filter.trim().split("\\s+")) {
                    queryBuilder.append("""
                         AND (m.title LIKE ?
                           OR m.director LIKE ?
                           OR CAST(m.year AS CHAR) LIKE ?
                           OR CAST(r.rating AS CHAR) LIKE ?
                           OR EXISTS (SELECT 1 FROM genres_in_movies gx
                                      JOIN genres gg ON gg.id = gx.genre_id
                                      WHERE gx.movie_id = m.id AND gg.name LIKE ?)
                           OR EXISTS (SELECT 1 FROM stars_in_movies sx
                                      JOIN stars ss ON ss.id = sx.star_id
                                      WHERE sx.movie_id = m.id AND ss.name LIKE ?))
                        """);
                    String contains = "%" + token + "%";
                    String prefix = token + "%";
                    queryParams.add(contains);  // title
                    queryParams.add(contains);  // director
                    queryParams.add(prefix);    // year (prefix so "199" matches the 1990s while typing)
                    queryParams.add(prefix);    // rating (prefix so "8" matches 8.x)
                    queryParams.add(contains);  // genre
                    queryParams.add(contains);  // star
                }
            }

            // Append ordering and limit/offset for the CTE
            queryBuilder.append(String.format("""
                %s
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
                 %s
                 """, cteOrderBy, outerOrderBy));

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

            long dbStart = System.nanoTime();
            ResultSet rs = statement.executeQuery();
            TimingLogger.addDbTime(System.nanoTime() - dbStart);
            JsonArray jsonArray = new JsonArray();

            while (rs.next()) {
                JsonObject jsonObject = new JsonObject();
                jsonObject.addProperty("movie_id", rs.getString("id"));
                jsonObject.addProperty("movie_title", rs.getString("title"));
                jsonObject.addProperty("movie_year", rs.getString("year"));
                jsonObject.addProperty("movie_director", rs.getString("director"));
                jsonObject.addProperty("movie_genres", rs.getString("genres"));
                jsonObject.addProperty("movie_stars", rs.getString("stars"));
                jsonObject.addProperty("star_ids", rs.getString("star_ids"));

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
            TimingLogger.log(System.nanoTime() - tsStart, TimingLogger.getDbTime());
        }
    }

    // Helper method: Strictly validate inputs to prevent SQL injection
    private String buildOrderByClause(String firstSort, String firstOrder, String secondSort, String secondOrder, String ratingPrefix, String titlePrefix) {
        String ratingCol = ratingPrefix + ".rating";
        String titleCol = titlePrefix + ".title";

        // default rating DESC, title ASC
        if (firstSort == null || firstSort.trim().isEmpty() ||
                firstOrder == null || firstOrder.trim().isEmpty()) {
            return String.format(" ORDER BY %s DESC, %s ASC ", ratingCol, titleCol);
        }

        String col1 = "rating".equalsIgnoreCase(firstSort) ? ratingCol : titleCol;
        String dir1 = "desc".equalsIgnoreCase(firstOrder) ? "DESC" : "ASC";

        // Primary sort only
        if (secondSort == null || secondSort.trim().isEmpty() ||
                secondOrder == null || secondOrder.trim().isEmpty()) {
            return String.format(" ORDER BY %s %s ", col1, dir1);
        }

        // Secondary sort
        String col2 = "title".equalsIgnoreCase(secondSort) ? titleCol : ratingCol;
        String dir2 = "desc".equalsIgnoreCase(secondOrder) ? "DESC" : "ASC";

        // Tie-breaker fallback if both chosen columns are identical
        if (col1.equals(col2)) {
            if (col1.equals(titleCol)) {
                col2 = ratingCol;
                dir2 = "DESC";
            } else {
                col2 = titleCol;
                dir2 = "ASC";
            }
        }

        return String.format(" ORDER BY %s %s, %s %s ", col1, dir1, col2, dir2);
    }
}