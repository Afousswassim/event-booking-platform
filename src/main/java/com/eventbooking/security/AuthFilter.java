package com.eventbooking.security;

import com.eventbooking.model.Role;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@WebFilter(urlPatterns = {"/auth/*", "/login", "/register", "/logout",
        "/client/*", "/admin/*", "/agent/*", "/my-reservations", "/my-tickets", "/invite/*"})
public class AuthFilter implements Filter {
    public static final String CSRF_HEADER = "X-CSRF-Token";
    public static final String CSRF_FIELD = "csrfToken";

    @Override
    public void doFilter(ServletRequest input, ServletResponse output, FilterChain chain)
            throws IOException, ServletException {
        var request = (HttpServletRequest) input;
        var response = (HttpServletResponse) output;
        String path = request.getServletPath() + Objects.toString(request.getPathInfo(), "");
        boolean authRoute = path.equals("/auth") || path.startsWith("/auth/")
                || path.equals("/login") || path.equals("/register") || path.equals("/logout");
        String method = request.getMethod();
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        request.setCharacterEncoding(StandardCharsets.UTF_8);

        HttpSession session = request.getSession(false);
        AuthSession.Identity identity = AuthSession.identity(session);
        boolean readMethod = "GET".equals(method) || "HEAD".equals(method);
        if (!isPublic(path, readMethod)) {
            if (identity == null) {
                if ((isClientPage(path) || isAccountPage(path)) && readMethod) {
                    String eventId = "/my-reservations".equals(path) ? request.getParameter("eventId") : null;
                    String continuation = eventId != null && eventId.matches("[1-9][0-9]{0,18}") ? "?eventId=" + eventId : "";
                    response.sendRedirect(request.getContextPath() + "/login" + continuation);
                } else {
                    AuthResponse.error(response, 401, "authentication_required");
                }
                return;
            }
            Role required = requiredRole(path);
            if (required != null && identity.role() != required) {
                respondForbidden(request, response, path, method, identity);
                return;
            }
        }

        if (!method.equals("GET") && !method.equals("HEAD") && !method.equals("OPTIONS")) {
            if (authRoute && request.getQueryString() != null) {
                AuthResponse.error(response, 400, "unexpected_query");
                return;
            }
            String token = request.getHeader(CSRF_HEADER);
            if (token == null && request.getQueryString() == null && method.equals("POST")) {
                token = request.getParameter(CSRF_FIELD);
            }
            if (!AuthSession.validCsrf(session, token)) {
                AuthResponse.error(response, 403, "invalid_csrf");
                return;
            }
        }

        chain.doFilter(request, response);
    }

    private static boolean isPublic(String path, boolean readMethod) {
        if (readMethod && isInvitePath(path)) {
            return true;
        }
        return switch (path) {
            case "/auth/csrf", "/auth/register", "/auth/login", "/register", "/login" -> true;
            default -> false;
        };
    }

    private static boolean isInvitePath(String path) {
        return path.equals("/invite") || path.startsWith("/invite/");
    }

    private static Role requiredRole(String path) {
        if (path.equals("/auth/access/client") || path.equals("/client") || path.startsWith("/client/")
                || isClientPage(path) || isInvitePath(path)) {
            return Role.CLIENT;
        }
        if (path.equals("/auth/access/admin") || path.equals("/admin") || path.startsWith("/admin/")) {
            return Role.ADMIN;
        }
        if (path.equals("/auth/access/agent") || path.equals("/agent") || path.startsWith("/agent/")) {
            return Role.AGENT;
        }
        return null;
    }

    private static boolean isClientPage(String path) {
        return path.equals("/my-reservations") || path.equals("/my-tickets");
    }

    private static void respondForbidden(HttpServletRequest request, HttpServletResponse response,
                                         String path, String method, AuthSession.Identity identity)
            throws IOException, ServletException {
        boolean isApiRoute = path.equals("/auth") || path.startsWith("/auth/");
        String accept = Objects.toString(request.getHeader("Accept"), "");
        boolean wantsHtml = !isApiRoute
                && ("GET".equals(method) || "HEAD".equals(method))
                && accept.contains("text/html")
                && !accept.contains("application/json");
        if (wantsHtml) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            request.setAttribute("forbiddenHomePath", identity.role().getHomePath());
            request.getRequestDispatcher("/WEB-INF/views/error/403.jsp").forward(request, response);
            return;
        }
        AuthResponse.error(response, 403, "forbidden");
    }

    private static boolean isAccountPage(String path) {
        return path.equals(Role.CLIENT.getHomePath())
                || path.equals(Role.ADMIN.getHomePath())
                || path.startsWith(Role.ADMIN.getHomePath() + "/")
                || path.equals(Role.AGENT.getHomePath())
                || path.startsWith(Role.AGENT.getHomePath() + "/")
                || path.equals("/client/profile")
                || path.equals("/client/notifications");
    }
}
