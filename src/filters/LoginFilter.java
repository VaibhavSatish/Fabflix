package filters;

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
 * Servlet Filter implementation class filters.LoginFilter
 */
// Disabled for JMeter performance measurement
// @WebFilter(filterName = "filters.LoginFilter", urlPatterns = "/*")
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
        allowedURIs.add("employee_login.js");
        allowedURIs.add("api/employee-login");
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
        String requestURI = httpRequest.getRequestURI();

        if (this.isUrlAllowedWithoutLogin(requestURI)) {
            chain.doFilter(request, response);
            return;
        }

        HttpSession session = httpRequest.getSession(false);
        boolean employeeLoggedIn = session != null && Boolean.TRUE.equals(session.getAttribute("employee"));
        boolean customerLoggedIn = session != null &&
                (Boolean.TRUE.equals(session.getAttribute("authenticated")) || session.getAttribute("user") != null);

        if (isEmployeePage(requestURI)) {
            if (employeeLoggedIn) {
                chain.doFilter(request, response);
            } else {
                httpResponse.sendRedirect(httpRequest.getContextPath() + "/_dashboard");
            }
            return;
        }

        if (customerLoggedIn) {
            chain.doFilter(request, response);
        } else {
            httpResponse.sendRedirect(httpRequest.getContextPath() + "/login.html");
        }
    }

    private boolean isEmployeePage(String requestURI) {
        String uri = requestURI.toLowerCase();
        return uri.contains("dashboard.html")
                || uri.contains("dashboard.js")
                || uri.contains("/api/dashboard");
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
