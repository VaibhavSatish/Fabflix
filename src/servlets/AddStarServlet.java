package servlets;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import data_retriever.AddStarDataRetriever;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Serial;

@WebServlet(name = "servlets.AddStarServlet", urlPatterns = "/api/dashboard/star")
public class AddStarServlet extends HttpServlet {
    @Serial
    private static final long serialVersionUID = 1L;

    private final Gson gson = new Gson();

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

        try {
            String starId = AddStarDataRetriever.addStar(name, birthYear);
            sendJson(response, HttpServletResponse.SC_OK, 0, "Star added with id " + starId + ".");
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
