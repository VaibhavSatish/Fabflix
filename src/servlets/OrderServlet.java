package servlets;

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
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.Map;

// Declaring WebServlet mapped to "/api/order"
@WebServlet(name = "servlets.OrderServlet", urlPatterns = "/api/order")
public class OrderServlet extends HttpServlet {
    private static final long serialVersionUID = 2L;

    private DataSource dataSource;

    @Override
    public void init(ServletConfig config) {
        try {
            dataSource = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            e.printStackTrace();
        }
    }

    private Date parseExpirationDate(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty()) {
            return null;
        }
        String trimmed = dateStr.trim();
        String[] formats = {"yyyy-MM-dd", "MM/dd/yyyy", "yyyy/MM/dd", "MM-dd-yyyy"};
        for (String format : formats) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(format);
                sdf.setLenient(false);
                java.util.Date parsed = sdf.parse(trimmed);
                return new Date(parsed.getTime());
            } catch (Exception ignored) {}
        }
        try {
            return Date.valueOf(trimmed);
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
     */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {

        response.setContentType("application/json"); // Response MIME type
        PrintWriter out = response.getWriter();
        JsonObject responseJsonObject = new JsonObject();

        HttpSession session = request.getSession();
        Boolean isAuth = (Boolean) session.getAttribute("authenticated");
        if (!Boolean.TRUE.equals(isAuth)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            responseJsonObject.addProperty("errorMessage", "Login required");
            out.write(responseJsonObject.toString());
            out.close();
            return;
        }

        // Retrieve form fields from POST body
        String firstName = request.getParameter("firstName");
        String lastName = request.getParameter("lastName");
        String cardNumber = request.getParameter("cardNumber");
        String expirationDateStr = request.getParameter("expirationDate");

        try (Connection conn = dataSource.getConnection()) {

            // 1. Verify credit card details in the credit_cards table
            String verifyCardQuery = """
                    SELECT id 
                    FROM credit_cards
                    WHERE id = ? AND first_name = ? AND last_name = ? AND expiration = ?
                    """;

            Date expirationDate = parseExpirationDate(expirationDateStr);
            boolean cardValid = false;
            if (expirationDate != null && cardNumber != null && firstName != null && lastName != null) {
                try (PreparedStatement cardStmt = conn.prepareStatement(verifyCardQuery)) {
                    cardStmt.setString(1, cardNumber.trim());
                    cardStmt.setString(2, firstName.trim());
                    cardStmt.setString(3, lastName.trim());
                    cardStmt.setDate(4, expirationDate);

                    try (ResultSet rs = cardStmt.executeQuery()) {
                        if (rs.next()) {
                            cardValid = true;
                        }
                    }
                }
            }

            // 2. Handle invalid payment information
            if (!cardValid) {
                responseJsonObject.addProperty("status", "fail");
                responseJsonObject.addProperty("message", "Invalid credit card information. Please try again.");
                response.setStatus(200); // 200 OK with failed transaction status payload
                out.write(responseJsonObject.toString());
                return;
            }

            // Resolve customerId if not already in session
            Integer customerId = (Integer) session.getAttribute("customerId");
            if (customerId == null) {
                String userEmail = (String) session.getAttribute("user");
                if (userEmail != null && !userEmail.trim().isEmpty()) {
                    String findCustQuery = "SELECT id FROM customers WHERE email = ?";
                    try (PreparedStatement custStmt = conn.prepareStatement(findCustQuery)) {
                        custStmt.setString(1, userEmail.trim());
                        try (ResultSet rs = custStmt.executeQuery()) {
                            if (rs.next()) {
                                customerId = rs.getInt("id");
                                session.setAttribute("customerId", customerId);
                            }
                        }
                    }
                }
            }
            if (customerId == null && cardNumber != null) {
                String findCustByCard = "SELECT id FROM customers WHERE credit_card_id = ? OR (first_name = ? AND last_name = ?) LIMIT 1";
                try (PreparedStatement custStmt = conn.prepareStatement(findCustByCard)) {
                    custStmt.setString(1, cardNumber.trim());
                    custStmt.setString(2, firstName != null ? firstName.trim() : "");
                    custStmt.setString(3, lastName != null ? lastName.trim() : "");
                    try (ResultSet rs = custStmt.executeQuery()) {
                        if (rs.next()) {
                            customerId = rs.getInt("id");
                            session.setAttribute("customerId", customerId);
                        }
                    }
                }
            }

            // Retrieve shopping cart from session (supports both "cart" and "previousItems")
            @SuppressWarnings("unchecked")
            Map<String, Integer> cart = (Map<String, Integer>) session.getAttribute("cart");
            if (cart == null || cart.isEmpty()) {
                cart = (Map<String, Integer>) session.getAttribute("previousItems");
            }

            if (cart == null || cart.isEmpty()) {
                responseJsonObject.addProperty("status", "fail");
                responseJsonObject.addProperty("message", "Your cart is empty. Please add items before placing an order.");
                response.setStatus(200);
                out.write(responseJsonObject.toString());
                return;
            }

            // 3. Payment succeeded -> Insert order items into the sales table
            String insertSaleQuery = """
                    INSERT INTO sales (customer_id, movie_id, sale_date, quantity) 
                    VALUES (?, ?, CURDATE(), ?)
                    """;

            String findMovieQuery = "SELECT id FROM movies WHERE id = ? OR title = ? LIMIT 1";

            try (PreparedStatement saleStmt = conn.prepareStatement(insertSaleQuery);
                 PreparedStatement findMovieStmt = conn.prepareStatement(findMovieQuery)) {

                for (Map.Entry<String, Integer> entry : cart.entrySet()) {
                    String itemKey = entry.getKey();
                    int quantity = (entry.getValue() != null && entry.getValue() > 0) ? entry.getValue() : 1;

                    String resolvedMovieId = null;
                    findMovieStmt.setString(1, itemKey);
                    findMovieStmt.setString(2, itemKey);
                    try (ResultSet rs = findMovieStmt.executeQuery()) {
                        if (rs.next()) {
                            resolvedMovieId = rs.getString("id");
                        }
                    }

                    if (resolvedMovieId == null) {
                        resolvedMovieId = itemKey;
                    }

                    saleStmt.setInt(1, customerId != null ? customerId : 0);
                    saleStmt.setString(2, resolvedMovieId);
                    saleStmt.setInt(3, quantity);
                    saleStmt.addBatch();
                }
                saleStmt.executeBatch();
            }

            // 4. Clear shopping cart and return success status
            session.removeAttribute("cart");
            session.removeAttribute("previousItems");

            responseJsonObject.addProperty("status", "success");
            responseJsonObject.addProperty("message", "Order placed successfully!");
            response.setStatus(200);

            // Log operation details
            request.getServletContext().log("Order successfully placed for customer ID: " + customerId);

            out.write(responseJsonObject.toString());

        } catch (Exception e) {
            // Write error details JSON object to output
            responseJsonObject.addProperty("status", "error");
            responseJsonObject.addProperty("errorMessage", e.getMessage());
            out.write(responseJsonObject.toString());

            // Set response status code to 500
            response.setStatus(500);
        } finally {
            out.close();
        }
    }
}