package servlets;// This annotation maps this Java Servlet Class to a URL

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@WebServlet(name = "servlets.SingleStarServlet", urlPatterns = "/api/star")
public class SingleStarServlet extends HttpServlet {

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

            // Construct a query with parameter represented by "?"
            // Movies are ordered newest first, ties alphabetical (id last so titles and ids always pair up).
            // Separated by '|' instead of ', ' because some movie titles contain commas.
            String query = """
                   SELECT s.name, s.birth_year,
                          GROUP_CONCAT(m.title ORDER BY m.year DESC, m.title ASC, m.id ASC SEPARATOR '|') AS titles,
                          GROUP_CONCAT(m.id ORDER BY m.year DESC, m.title ASC, m.id ASC SEPARATOR '|') AS movie_ids
                   FROM stars s
                   LEFT JOIN stars_in_movies sm ON s.id = sm.star_id
                   LEFT JOIN movies m ON m.id = sm.movie_id
                   WHERE s.id = ?
                   GROUP BY s.id, s.name, s.birth_year
                   """;

            // Declare our statement
            PreparedStatement statement = conn.prepareStatement(query);

            // Set the parameter represented by "?" in the query to the id we get from url,
            // num 1 indicates the first "?" in the query
            statement.setString(1, id);

            // Perform the query
            ResultSet rs = statement.executeQuery();

            JsonArray jsonArray = new JsonArray();

            // Iterate through each row of rs
            while (rs.next()) {


                String starName = rs.getString("name");
                String birthYear = rs.getString("birth_year");
                String movieTitles = rs.getString("titles");
                String movieIDS = rs.getString("movie_ids");
                // Create a JsonObject based on the data we retrieve from rs

                JsonObject jsonObject = new JsonObject();
                jsonObject.addProperty("star_name", starName);
                jsonObject.addProperty("birth_year", birthYear);
                jsonObject.addProperty("movie_titles", movieTitles);
                jsonObject.addProperty("movie_ids", movieIDS);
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
        }

        // Always remember to close db connection after usage. Here it's done by try-with-resources

    }

}