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
import java.util.HashMap;
import java.util.Map;

@WebServlet(name = "ShoppingCartServlet", urlPatterns = "/api/cart")

public class ShoppingCartServlet extends HttpServlet {
    public void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        // Gets an instance of current session on the request
        HttpSession session = request.getSession();
        // Retrieves data named "previousItems" from session
        @SuppressWarnings("unchecked")
        HashMap<String, Integer> previousItems = (HashMap<String, Integer>) session.getAttribute("previousItems");

        // If "previousItems" is not found it means this is a new user so we create a new previousItems
        // ArrayList for the user
        if (previousItems == null) {
            // Initialize a new HashMap to store items and their quantities
            previousItems = new HashMap<>();
            session.setAttribute("previousItems", previousItems);
        }
        // Log to localhost log
        request.getServletContext().log("getting " + previousItems.size() + " items");
        // Get parameter that sent by GET request url
        String itemTitle = request.getParameter("title");
        if (itemTitle == null || itemTitle.trim().isEmpty()) {
            itemTitle = request.getParameter("newItem");
        }
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        PrintWriter out = response.getWriter();

        boolean mutating = itemTitle != null && !itemTitle.trim().isEmpty();
        Boolean isAuth = (Boolean) session.getAttribute("authenticated");
        if (mutating && !Boolean.TRUE.equals(isAuth)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            JsonObject error = new JsonObject();
            error.addProperty("errorMessage", "Login required");
            out.write(error.toString());
            out.flush();
            out.close();
            return;
        }

        JsonArray jsonArray = new JsonArray();
        int count = 0;
        String action = request.getParameter("action");
        String quantityStr = request.getParameter("quantity");
        int quantityToAdd = 1;
        synchronized (previousItems) {
            if (itemTitle != null && !itemTitle.trim().isEmpty()) {
                if ("increase".equalsIgnoreCase(action)) {
                    previousItems.put(itemTitle, previousItems.getOrDefault(itemTitle, 0) + 1);
                } else if ("decrease".equalsIgnoreCase(action)) {
                    int currentQty = previousItems.getOrDefault(itemTitle, 0);
                    if (currentQty > 1) {
                        previousItems.put(itemTitle, currentQty - 1);
                    } else {
                        // Remove item if quantity drops to 0 or below
                        previousItems.remove(itemTitle);
                    }
                } else if ("delete".equalsIgnoreCase(action)) {
                    previousItems.remove(itemTitle);
                } else {
                    // Default behavior: add item with custom or default quantity
                    quantityToAdd = 1;
                    if (quantityStr != null) {
                        try {
                            quantityToAdd = Integer.parseInt(quantityStr);
                        } catch (NumberFormatException ignored) {}
                    }
                    previousItems.put(itemTitle, previousItems.getOrDefault(itemTitle, 0) + quantityToAdd);
                }
            }
        }


        synchronized (previousItems) {
            for (Map.Entry<String, Integer> entry : previousItems.entrySet()) {
                count++;
                JsonObject itemObj = new JsonObject();
                itemObj.addProperty("title", entry.getKey());
                itemObj.addProperty("quantity", entry.getValue());
                jsonArray.add(itemObj);
            }
        }

        JsonObject responseJson = new JsonObject();
        responseJson.addProperty("totalItems", count);
        responseJson.add("items", jsonArray);

        // Send JSON response
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        try (out) {
            out.print(responseJson.toString());
            out.flush();
        }
    }
}
