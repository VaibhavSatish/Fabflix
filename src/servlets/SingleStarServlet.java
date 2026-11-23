package servlets;// This annotation maps this Java Servlet Class to a URL

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import data_retriever.SingleStarDataRetriever;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.bson.Document;


import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;

@WebServlet(name = "servlets.SingleStarServlet", urlPatterns = "/api/star")
public class SingleStarServlet extends HttpServlet {

    private static final long serialVersionUID = 2L;


    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {

        response.setContentType("application/json"); // Response mime type

        // Retrieve parameter id from url request.
        String id = request.getParameter("id");

        // The log message can be found in localhost log
        request.getServletContext().log("getting id: " + id);

        // Output stream to STDOUT
        PrintWriter out = response.getWriter();
        String starName = null;
        Integer birthYear = null;
        String movieTitles = null;
        String movieIDs = null;

        // Get a connection from dataSource and let resource manager close the connection after usage.
        try {
            Document singleStarDocument = SingleStarDataRetriever.retrieveSingleStarData(id);
            if (singleStarDocument != null) {
                List<Document> moviesDocuments = singleStarDocument.getList("movies", Document.class);
                StringBuilder movieTitleBuilder = new StringBuilder();
                StringBuilder movieIDsBuilder = new StringBuilder();
                for (Document movieDocument : moviesDocuments) {
                    movieTitleBuilder.append(movieDocument.getString("title"));
                    movieTitleBuilder.append("|");
                    movieIDsBuilder.append(movieDocument.getString("id"));
                    movieIDsBuilder.append("|");
                }
                movieIDsBuilder.deleteCharAt(-1);
                movieTitleBuilder.deleteCharAt(-1);
                movieTitles = movieTitleBuilder.toString();
                movieIDs = movieIDsBuilder.toString();
                starName = singleStarDocument.getString("name");
                birthYear = singleStarDocument.getInteger("birthYear");


            }


            JsonArray jsonArray = new JsonArray();



            // Create a JsonObject based on the data we retrieve from rs

            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("star_name", starName);
            jsonObject.addProperty("birth_year", birthYear);
            jsonObject.addProperty("movie_titles", movieTitles);
            jsonObject.addProperty("movie_ids", movieIDs);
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