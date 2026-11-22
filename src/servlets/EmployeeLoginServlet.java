package servlets;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.jasypt.util.password.PasswordEncryptor;
import org.jasypt.util.password.StrongPasswordEncryptor;
import recaptcha.RecaptchaVerifyUtils;
import utils.LoginPayload;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@WebServlet(name = "servlets.EmployeeLoginServlet", urlPatterns = "/api/employee-login")
public class EmployeeLoginServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    private DataSource dataSource;
    private final PasswordEncryptor passwordEncryptor = new StrongPasswordEncryptor();
    private final Gson gson = new Gson();

    @Override
    public void init(ServletConfig config) throws ServletException {
        super.init(config);
        try {
            InitialContext ctx = new InitialContext();
            dataSource = (DataSource) ctx.lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            throw new ServletException("Failed to lookup JDBC DataSource", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        LoginPayload login;
        try (BufferedReader reader = request.getReader()) {
            login = gson.fromJson(reader, LoginPayload.class);
            if (login == null || login.email == null || login.password == null) {
                sendJsonResponse(response, HttpServletResponse.SC_OK, -1, "Invalid request payload.");
                return;
            }
        } catch (JsonSyntaxException e) {
            sendJsonResponse(response, HttpServletResponse.SC_OK, -1, "Malformed JSON.");
            return;
        }

        // Check reCAPTCHA status safely using our unified response helper
        if (!RecaptchaVerifyUtils.verify(login.recaptcha)) {
            sendJsonResponse(response, HttpServletResponse.SC_OK, -2, "Recaptcha failed!");
            return;
        }

        String query = """
            SELECT password, fullname
            FROM employees
            WHERE email = ?
            """;

        int statusCode = 1; // 1 means login failure by default
        String employee_name = null;

        try (Connection conn = dataSource.getConnection();
             PreparedStatement statement = conn.prepareStatement(query)) {

            statement.setString(1, login.email);

            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    String dbId = rs.getString("fullname");
                    String storedHash = rs.getString("password");

                    if (passwordEncryptor.checkPassword(login.password, storedHash)) {
                        statusCode = 0; // Success
                        employee_name = dbId;
                    }
                }
            }

            if (statusCode == 0) {
                // Invalidate old session / create a fresh session to prevent session fixation
                HttpSession oldSession = request.getSession(false);
                if (oldSession != null) {
                    oldSession.invalidate();
                }

                HttpSession session = request.getSession(true);
                session.setAttribute("authenticated", true);
                session.setAttribute("employee", true);
                session.setAttribute("user", login.email);
                session.setAttribute("employee_name", employee_name);

                sendJsonResponse(response, HttpServletResponse.SC_OK, 0, null);
            } else {
                sendJsonResponse(response, HttpServletResponse.SC_OK, 1, null);
            }

        } catch (Exception e) {
            getServletContext().log("Login error for email: " + login.email, e);
            sendJsonResponse(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, -1, "Internal server error.");
        }
    }

    private void sendJsonResponse(HttpServletResponse response, int httpStatus, int code, String errorMessage) throws IOException {
        response.setStatus(httpStatus);
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("code", code);
        if (errorMessage != null) {
            jsonObject.addProperty("errorMessage", errorMessage);
        }

        // Single location where response writer is opened, flushed, and closed safely
        try (PrintWriter out = response.getWriter()) {
            out.write(jsonObject.toString());
            out.flush();
        }
    }
}
