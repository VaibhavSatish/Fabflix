import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Servlet Filter implementation class LoginFilter
 */
@WebFilter(filterName = "LoginFilter", urlPatterns = "/*")
public class LoginFilter implements Filter {
    private final List<String> allowedURIs = new ArrayList<>();

    /**
     * @see Filter#init(FilterConfig)
     */
    @Override
    public void init(FilterConfig fConfig) {
        allowedURIs.add("login.html");
        allowedURIs.add("login.js");
        allowedURIs.add("login.css");
        allowedURIs.add("api/login");
        allowedURIs.add("employee_login.html");
        allowedURIs.add("api/fabflix/_dashboard");
        allowedURIs.add("favicon.ico");
    }

    /**
     * @see Filter#doFilter(ServletRequest, ServletResponse, FilterChain)
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        // Check if the current request is for an allowed URL without login
        if (this.isUrlAllowedWithoutLogin(httpRequest.getRequestURI())) {
            chain.doFilter(request, response);
            return;
        }

        // Check if user session is valid / user is logged in
        HttpSession session = httpRequest.getSession(false);
        boolean isLoggedIn = session != null &&
                (Boolean.TRUE.equals(session.getAttribute("authenticated")) || session.getAttribute("user") != null);

        if (isLoggedIn) {
            chain.doFilter(request, response);
        } else {
            // Redirect to login.html
            httpResponse.sendRedirect(httpRequest.getContextPath() + "/login.html");
        }
    }

    private boolean isUrlAllowedWithoutLogin(String requestURI) {
        String uri = requestURI.toLowerCase().trim();
        while (uri.endsWith("/") && uri.length() > 1) {
            uri = uri.substring(0, uri.length() - 1);
        }
        for (String allowed : allowedURIs) {
            if (uri.endsWith("/" + allowed) || uri.equals(allowed) || uri.endsWith(allowed)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @see Filter#destroy()
     */
    @Override
    public void destroy() {
    }
}
