package cn.shopbooking.account;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class AccountSessionFilter extends OncePerRequestFilter {
    private final AccountManagement accounts;
    AccountSessionFilter(AccountManagement accounts) { this.accounts = accounts; }
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !(path.startsWith("/api/v1/admin/") || path.startsWith("/api/v1/owner/") || path.startsWith("/api/v1/employee/")
                || path.startsWith("/api/v1/reader/") || path.equals("/api/v1/auth/me")
                || ("POST".equals(request.getMethod()) && path.matches("/api/v1/public/[^/]+/bookings")));
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Accounts.Viewer viewer && !accounts.valid(viewer)) {
            if (request.getSession(false) != null) request.getSession(false).invalidate();
            SecurityContextHolder.clearContext();
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":\"ACCOUNT_SESSION_EXPIRED\",\"message\":\"账号状态或密码已变更，请重新登录。\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
