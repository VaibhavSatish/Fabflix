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
import java.sql.Types;

@WebServlet(name = "servlets.AddStarServlet", urlPatterns = "/api/dashboard/star")
public class AddStarServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    private DataSource dataSource;
    private final Gson gson = new Gson();

    @Override
    public void init(ServletConfig config) throws ServletException {
        super.init(config);
        try {
            dataSource = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/moviedb");
        } catch (NamingException e) {
            throw new ServletException("Failed to lookup JDBC DataSource", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (!isEmployee(request)) {
            sendJson(response, HttpServletResponse.SC_UNAUTHORIZED, -1, "Employee login required.");
            return;
        }

        JsonObject payload;
        try (BufferedReader reader = request.getReader()) {
            payload = gson.fromJson(reader, JsonObject.class);
        } catch (JsonSyntaxException e) {
            sendJson(response, HttpServletResponse.SC_OK, -1, "Malformed JSON.");
            return;
        }

        if (payload == null || !payload.has("name") || payload.get("name").isJsonNull()) {
            sendJson(response, HttpServletResponse.SC_OK, -1, "Star name is required.");
            return;
        }

        String name = payload.get("name").getAsString().trim();
        if (name.isEmpty()) {
            sendJson(response, HttpServletResponse.SC_OK, -1, "Star name is required.");
            return;
        }

        Integer birthYear = null;
        if (payload.has("birthYear") && !payload.get("birthYear").isJsonNull()) {
            String yearText = payload.get("birthYear").getAsString().trim();
            if (!yearText.isEmpty()) {
                try {
                    birthYear = Integer.parseInt(yearText);
                } catch (NumberFormatException e) {
                    sendJson(response, HttpServletResponse.SC_OK, -1, "Birth year must be a number.");
                    return;
                }
            }
        }

        String insertSql = "INSERT INTO stars (id, name, birth_year) VALUES (?, ?, ?)";
        String nextIdSql = """
                SELECT IFNULL(MAX(CAST(SUBSTRING(id, 3) AS UNSIGNED)), 0) AS max_num
                FROM stars
                WHERE id REGEXP '^nm[0-9]+$'
                """;

        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int nextNum;
                try (PreparedStatement nextIdStatement = conn.prepareStatement(nextIdSql);
                     ResultSet rs = nextIdStatement.executeQuery()) {
                    rs.next();
                    nextNum = rs.getInt("max_num") + 1;
                }

                String starId = "nm" + String.format("%07d", nextNum);
                try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
                    insert.setString(1, starId);
                    insert.setString(2, name);
                    if (birthYear == null) {
                        insert.setNull(3, Types.INTEGER);
                    } else {
                        insert.setInt(3, birthYear);
                    }
                    insert.executeUpdate();
                }

                conn.commit();
                sendJson(response, HttpServletResponse.SC_OK, 0, "Star added with id " + starId + ".");
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (Exception e) {
            getServletContext().log("Add star error", e);
            sendJson(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, -1, "Failed to add star.");
        }
    }

    private boolean isEmployee(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && Boolean.TRUE.equals(session.getAttribute("employee"));
    }

    private void sendJson(HttpServletResponse response, int httpStatus, int code, String message) throws IOException {
        response.setStatus(httpStatus);
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("code", code);
        jsonObject.addProperty("message", message);
        try (PrintWriter out = response.getWriter()) {
            out.write(jsonObject.toString());
        }
    }
}
