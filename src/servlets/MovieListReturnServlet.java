package servlets;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;

@WebServlet(name = "servlets.MovieListReturnServlet", urlPatterns = "/api/movie-list-back")
public class MovieListReturnServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpSession session = request.getSession();
        String lastQuery = (String) session.getAttribute("lastMovieListState");

        String contextPath = request.getContextPath();
        if (lastQuery != null && !lastQuery.trim().isEmpty()) {
            response.sendRedirect(contextPath + "/movies.html?" + lastQuery);
        } else {
            response.sendRedirect(contextPath + "/movies.html");
        }
    }
}