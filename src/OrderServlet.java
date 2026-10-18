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
import java.util.Map;

// Declaring WebServlet mapped to "/api/place-order"
@WebServlet(name = "OrderServlet", urlPatterns = "/api/order")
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

        Integer customerId = (Integer) session.getAttribute("customerId");

        @SuppressWarnings("unchecked")
        Map<String, Integer> cart = (Map<String, Integer>) session.getAttribute("cart");

        try (Connection conn = dataSource.getConnection()) {

            // 1. Verify credit card details in the creditcards table
            String verifyCardQuery = """
                    SELECT id 
                    FROM credit_cards
                    WHERE id = ? AND first_name = ? AND last_name = ? AND expiration = ?
                    """;

            boolean cardValid = false;
            try (PreparedStatement cardStmt = conn.prepareStatement(verifyCardQuery)) {
                cardStmt.setString(1, cardNumber);
                cardStmt.setString(2, firstName);
                cardStmt.setString(3, lastName);
                cardStmt.setDate(4, Date.valueOf(expirationDateStr));

                try (ResultSet rs = cardStmt.executeQuery()) {
                    if (rs.next()) {
                        cardValid = true;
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

            // 3. Payment succeeded -> Insert order items into the sales table
            String insertSaleQuery = """
                    INSERT INTO sales (customer_id, movie_id, sale_date, quantity) 
                    VALUES (?, ?, CURDATE(), ?)
                    """;

            try (PreparedStatement saleStmt = conn.prepareStatement(insertSaleQuery)) {
                if (cart != null && !cart.isEmpty()) {
                    for (Map.Entry<String, Integer> entry : cart.entrySet()) {
                        String movieId = entry.getKey();
                        int quantity = entry.getValue();

                        saleStmt.setInt(1, customerId);
                        saleStmt.setString(2, movieId);
                        saleStmt.setInt(3, quantity);
                        saleStmt.addBatch();
                    }
                    saleStmt.executeBatch();
                }
            }

            // 4. Clear shopping cart and return success status
            session.removeAttribute("cart");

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