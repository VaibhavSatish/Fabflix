package servlets;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.io.Serial;

/**
 * Public employee entry point at /_dashboard.
 * The war context (fabflix) is already in the URL, so this mapping is just /_dashboard.
 */
@WebServlet(name = "servlets.DashboardEntryServlet", urlPatterns = "/_dashboard")
public class DashboardEntryServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        boolean employeeLoggedIn = session != null && Boolean.TRUE.equals(session.getAttribute("employee"));

        if (employeeLoggedIn) {
            response.sendRedirect(request.getContextPath() + "/dashboard.html");
            return;
        }

        request.getRequestDispatcher("/employee_login.html").forward(request, response);
    }
}
