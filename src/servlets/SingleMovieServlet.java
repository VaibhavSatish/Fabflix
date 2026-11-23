package servlets;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import data_retriever.SingleMovieDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.bson.Document;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;

@WebServlet(name = "servlets.SingleMovieServlet", urlPatterns = "/api/movie")
public class SingleMovieServlet extends HttpServlet {

    private static final long serialVersionUID = 2L;

    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {

        response.setContentType("application/json"); // Response mime type

        // Retrieve parameter id from url request.
        String id = request.getParameter("id");

        // The log message can be found in localhost log
        request.getServletContext().log("getting id: " + id);

        // Output stream to STDOUT
        PrintWriter out = response.getWriter();
        String starNames = null;
        String starIDs = null;
        String genres = null;
        String movieTitle = null;
        Integer movieYear = null;
        String movieDirector = null;
        Double movieRating = null;


        // Get a connection from dataSource and let resource manager close the connection after usage.
        try  {
            Document singleMovieDocument = SingleMovieDataRetriever.retrieveSingleMovie(id);
            if (singleMovieDocument != null) {
                List<Document> starDocuments = singleMovieDocument.getList("stars", Document.class);
                genres = String.join(", ", singleMovieDocument.getList("genres", String.class));
                StringBuilder starNamesBuilder = new StringBuilder();
                StringBuilder starIDsBuilder = new StringBuilder();
                for (Document starDocument : starDocuments) {
                    starNamesBuilder.append(starDocument.getString("name"));
                    starNamesBuilder.append(", ");
                    starIDsBuilder.append(starDocument.getString("_id"));
                    starIDsBuilder.append(", ");
                }
                starIDsBuilder.deleteCharAt(-1);
                starNamesBuilder.deleteCharAt(-1);
                starNames = starNamesBuilder.toString();
                starIDs = starIDsBuilder.toString();
                movieTitle = singleMovieDocument.getString("title");
                movieYear = singleMovieDocument.getInteger("year");
                movieDirector = singleMovieDocument.getString("director");
                movieRating = singleMovieDocument.getDouble("rating");



            }


            JsonArray jsonArray = new JsonArray();

            // Iterate through each row of rs


            // Create a JsonObject based on the data we retrieve from rs

            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("genre", genres);
            jsonObject.addProperty("stars_names", starNames);
            jsonObject.addProperty("stars_ids", starIDs); // "item1, item2, item
            jsonObject.addProperty("movie_title", movieTitle);
            jsonObject.addProperty("movie_year", movieYear);
            jsonObject.addProperty("movie_director", movieDirector);
            jsonObject.addProperty("movie_rating", movieRating);

            jsonArray.add(jsonObject);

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