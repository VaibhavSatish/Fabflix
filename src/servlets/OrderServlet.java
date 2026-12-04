package servlets;

import com.google.gson.JsonObject;
import data_retriever.OrderDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.Map;

@WebServlet(name = "servlets.OrderServlet", urlPatterns = "/api/order")
public class OrderServlet extends HttpServlet {
    private static final long serialVersionUID = 2L;

    /**
     * @see jakarta.servlet.http.HttpServlet#doPost(HttpServletRequest, HttpServletResponse)
     */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {

        response.setContentType("application/json");
        PrintWriter out = response.getWriter();
        JsonObject responseJsonObject = new JsonObject();

        HttpSession session = request.getSession();
        // Disabled for JMeter performance measurement
        // Boolean isAuth = (Boolean) session.getAttribute("authenticated");
        // if (!Boolean.TRUE.equals(isAuth)) {
        //     response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        //     responseJsonObject.addProperty("errorMessage", "Login required");
        //     out.write(responseJsonObject.toString());
        //     out.close();
        //     return;
        // }

        // Retrieve form fields from POST body
        String firstName       = request.getParameter("firstName");
        String lastName        = request.getParameter("lastName");
        String cardNumber      = request.getParameter("cardNumber");
        String expirationDate  = request.getParameter("expirationDate");

        // Retrieve user identity from session
        Integer customerId = (Integer) session.getAttribute("customerId");
        String  userEmail  = (String)  session.getAttribute("user");

        // Retrieve shopping cart from session
        @SuppressWarnings("unchecked")
        Map<String, Integer> cart = (Map<String, Integer>) session.getAttribute("cart");
        if (cart == null || cart.isEmpty()) {
            //noinspection unchecked
            cart = (Map<String, Integer>) session.getAttribute("previousItems");
        }

        try {
            OrderDataRetriever.OrderResult result = OrderDataRetriever.placeOrder(
                    firstName, lastName, cardNumber, expirationDate,
                    userEmail, customerId, cart);

            if (result.success) {
                // Clear shopping cart on success
                session.removeAttribute("cart");
                session.removeAttribute("previousItems");

                responseJsonObject.addProperty("status", "success");
                responseJsonObject.addProperty("message", result.message);
                response.setStatus(200);

                request.getServletContext().log("Order successfully placed for customer: " + userEmail);
            } else {
                responseJsonObject.addProperty("status", "fail");
                responseJsonObject.addProperty("message", result.message);
                response.setStatus(200);
            }

            out.write(responseJsonObject.toString());

        } catch (Exception e) {
            responseJsonObject.addProperty("status", "error");
            responseJsonObject.addProperty("errorMessage", e.getMessage());
            out.write(responseJsonObject.toString());
            response.setStatus(500);
        } finally {
            out.close();
        }
    }
}
