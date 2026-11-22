package servlets;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import data_retriever.EmployeeLoginDataRetriever;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.bson.Document;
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


        int statusCode = 1; // 1 means login failure by default
        String employeeName = null;
        String storedHashPassword = null;

        try {

            Document employeeLoginDocument = EmployeeLoginDataRetriever.retrieveEmployeeLoginData(login.email);
            if (employeeLoginDocument != null) {
                employeeName = employeeLoginDocument.getString("fullname");
                storedHashPassword = employeeLoginDocument.getString("password");
            }




            if (passwordEncryptor.checkPassword(login.password, storedHashPassword)) {
                statusCode = 0; // Success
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
                session.setAttribute("employee_name", employeeName);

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
