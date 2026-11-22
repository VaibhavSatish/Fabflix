package servlets;

import com.google.gson.*;


import jakarta.servlet.ServletConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import utils.SessionAttribute;

import javax.sql.DataSource;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;




// Declaring a WebServlet called MovieServlet, which maps to url "/api/movies"
@WebServlet(name = "AuthStatus", urlPatterns = "/api/auth/status")
public class AuthStatusServlet extends HttpServlet {

    @Serial
    private static final long serialVersionUID = 1L;
    private SessionAttribute<Boolean> authenticated;

    private DataSource dataSource;

    public void init(ServletConfig config) {
        this.authenticated = new SessionAttribute<>(Boolean.class, "authenticated");
    }


    /**
     * @see HttpServlet#doPost(HttpServletRequest, HttpServletResponse)
     */
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        /// "require_auth" == true if haven't login or cookie expired else false

        response.setContentType("application/json"); // Response mime type

        HttpSession session = request.getSession();

        Boolean isAuth = authenticated.get(session);
        boolean requireAuth = true;
        if (isAuth != null && isAuth.equals(Boolean.TRUE)) {
            requireAuth = false;
        }

        // Output stream to STDOUT
        try (PrintWriter out = response.getWriter()) {
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("require_auth", requireAuth);
            out.write(jsonObject.toString());
        }
        catch (Exception e) {
            e.printStackTrace();
            response.setStatus(500);
        }











    }
}