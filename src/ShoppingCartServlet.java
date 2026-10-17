// This annotation maps this Java Servlet Class to a URL
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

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

@WebServlet(name = "ShoppingCartServlet", urlPatterns = "/api/cart")

public class ShoppingCartServlet extends HttpServlet {
    public void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        // Gets an instance of current session on the request
        HttpSession session = request.getSession();
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        // Retrieves data named "previousItems" from session
        @SuppressWarnings("unchecked")
        ArrayList<String> previousItems = (ArrayList<String>) session.getAttribute("previousItems");

        // If "previousItems" is not found it means this is a new user so we create a new previousItems
        // ArrayList for the user
        if (previousItems == null) {
            // Add the newly created ArrayList to session, so that it could be retrieved next time
            previousItems = new ArrayList<>();
            session.setAttribute("previousItems", previousItems);
        }

        // Log to localhost log
        request.getServletContext().log("getting " + previousItems.size() + " items");
        // Get parameter that sent by GET request url
        String newItem = request.getParameter("newItem");
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        PrintWriter out = response.getWriter();
        JsonArray jsonArray = new JsonArray();
        synchronized (previousItems) {
            if (newItem != null) {
                previousItems.add(newItem);
            }
        }
        synchronized (previousItems) {
            for (String item : previousItems) {
                jsonArray.add(item);
            }
        }
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("totalItems", previousItems.size());
        jsonObject.add("items", jsonArray);

        // Send response
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        try (out) {
            out.print(jsonObject.toString());
            out.flush();
        }
    }
}
