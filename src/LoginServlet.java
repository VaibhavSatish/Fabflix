import com.google.gson.*;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;



// Declaring a WebServlet called MovieServlet, which maps to url "/api/movies"
@WebServlet(name = "LoginServlet", urlPatterns = "/api/login")
public class LoginServlet extends HttpServlet {

    @Serial
    private static final long serialVersionUID = 1L;

    private DataSource dataSource;



    public void init(ServletConfig config) {
        try {
            dataSource = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            e.printStackTrace();
        }
    }

    /**
     * @see HttpServlet#doPost(HttpServletRequest, HttpServletResponse)
     */
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        /// Returns a code -1 on error, 0 on success, 1 on failure

        response.setContentType("application/json"); // Response mime type

        HttpSession session = request.getSession();
        session.setAttribute("authenticated", false);
        session.removeAttribute("user");
        session.removeAttribute("customerId");

        LoginPayload login;


        // Output stream to STDOUT
        PrintWriter out = response.getWriter();
        try (BufferedReader reader = request.getReader()) {
            Gson gson = new Gson();
            login = gson.fromJson(reader, LoginPayload.class);
        }
        catch (JsonSyntaxException e) {
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("code", -1);
            out.write(jsonObject.toString());
            return;
        }
        if (!RecaptchaVerifyUtils.verify(login.recaptcha)) {
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("code", -2);
            out.write(jsonObject.toString());
            return;
        }

        String query =    """
                            SELECT id, first_name, last_name
                            FROM customers
                            WHERE email = ? AND password = ?
                          """;

        // Get a connection from dataSource and let resource manager close the connection after usage.
        try (Connection conn = dataSource.getConnection()) {

            // Declare our statement
            PreparedStatement statement = conn.prepareStatement(query);


            // Perform the query
            statement.setString(1, login.email);
            statement.setString(2, login.password);

            ResultSet rs = statement.executeQuery();

            // Iterate through each row of rs
            JsonObject jsonObject = new JsonObject();
            int success = 1;
            if (rs.next()) {
                int customerId = rs.getInt("id");
                success = 0;
                session.setAttribute("authenticated", true);
                session.setAttribute("user", login.email);
                session.setAttribute("customerId", customerId);
            }

            jsonObject.addProperty("code", success);

            rs.close();
            statement.close();

            // Log to localhost log

            // Write JSON string to output
            out.write(jsonObject.toString());
            // Set response status to 200 (OK)
            response.setStatus(200);

        } catch (Exception e) {

            // Write error message JSON object to output
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("errorMessage", e.getMessage());
            out.write(jsonObject.toString());

            // Set response status to 500 (Internal Server Error)
            response.setStatus(500);
        } finally {
            out.close();
        }

        // Always remember to close db connection after usage. Here it's done by try-with-resources

    }
}