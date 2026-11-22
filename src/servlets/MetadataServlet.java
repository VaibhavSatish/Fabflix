package servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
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
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@WebServlet(name = "servlets.MetadataServlet", urlPatterns = "/api/dashboard/metadata")
public class MetadataServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    private DataSource dataSource;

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
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        HttpSession session = request.getSession(false);
        if (session == null || !Boolean.TRUE.equals(session.getAttribute("employee"))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            JsonObject error = new JsonObject();
            error.addProperty("errorMessage", "Employee login required.");
            try (PrintWriter out = response.getWriter()) {
                out.write(error.toString());
            }
            return;
        }

        String query = """
                SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                ORDER BY TABLE_NAME, ORDINAL_POSITION
                """;

        try (Connection conn = dataSource.getConnection();
             PreparedStatement statement = conn.prepareStatement(query);
             ResultSet rs = statement.executeQuery()) {

            JsonArray tables = new JsonArray();
            String currentTable = null;
            JsonObject tableObject = null;
            JsonArray columns = null;

            while (rs.next()) {
                String tableName = rs.getString("TABLE_NAME");
                if (!tableName.equals(currentTable)) {
                    if (tableObject != null) {
                        tableObject.add("columns", columns);
                        tables.add(tableObject);
                    }
                    currentTable = tableName;
                    tableObject = new JsonObject();
                    tableObject.addProperty("name", tableName);
                    columns = new JsonArray();
                }

                JsonObject column = new JsonObject();
                column.addProperty("name", rs.getString("COLUMN_NAME"));
                column.addProperty("type", rs.getString("COLUMN_TYPE"));
                columns.add(column);
            }

            if (tableObject != null) {
                tableObject.add("columns", columns);
                tables.add(tableObject);
            }

            JsonObject result = new JsonObject();
            result.add("tables", tables);
            response.setStatus(HttpServletResponse.SC_OK);
            try (PrintWriter out = response.getWriter()) {
                out.write(result.toString());
            }
        } catch (Exception e) {
            getServletContext().log("Metadata error", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            JsonObject error = new JsonObject();
            error.addProperty("errorMessage", "Failed to load metadata.");
            try (PrintWriter out = response.getWriter()) {
                out.write(error.toString());
            }
        }
    }
}
