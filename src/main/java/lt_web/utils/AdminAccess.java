package lt_web.utils;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lt_web.entity.User;
import lt_web.security.CustomUserDetails;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class AdminAccess {
    private AdminAccess() {
    }

    public static boolean isAdmin(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            boolean hasAdminAuthority = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equalsIgnoreCase(a.getAuthority()));
            if (hasAdminAuthority) {
                return true;
            }
            if (auth.getPrincipal() instanceof CustomUserDetails cud && cud.getRoleid() == 1) {
                return true;
            }
        }
        if (request == null) {
            return false;
        }
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        Object accountObj = session.getAttribute(Constant.SESSION_ACCOUNT);
        return accountObj instanceof User account && account.getRoleid() == 1;
    }
}
