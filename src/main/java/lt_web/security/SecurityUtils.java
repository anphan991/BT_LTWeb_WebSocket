package lt_web.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lt_web.entity.User;
import lt_web.services.UserService;
import lt_web.utils.Constant;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

// tien ich doc va dong bo user giua spring security context va http session
public final class SecurityUtils {
    private SecurityUtils() {
    }

    public static boolean isAuthenticated() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
    }

    public static boolean hasAuthority(String authority) {
        if (authority == null || !isAuthenticated()) {
            return false;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        for (GrantedAuthority granted : auth.getAuthorities()) {
            if (authority.equals(granted.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    public static User resolveAuthenticatedUser(HttpServletRequest req, UserService userService) {
        if (req == null || !isAuthenticated()) {
            return null;
        }
        User user = resolveFromAuthentication(req, SecurityContextHolder.getContext().getAuthentication(), userService);
        return (user != null && user.isEnabled()) ? user : null;
    }

    public static void clearSessionAuth(HttpServletRequest req) {
        if (req == null) {
            return;
        }
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.removeAttribute(Constant.SESSION_ACCOUNT);
            session.removeAttribute(Constant.SESSION_USERNAME);
        }
    }

    public static User resolveCurrentUserWithoutSessionSync(HttpServletRequest req, UserService userService) {
        if (req == null) {
            return null;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            Object principal = auth.getPrincipal();
            if (principal instanceof CustomUserDetails cud && userService != null && cud.getId() != null) {
                User loaded = userService.get(cud.getId());
                if (loaded != null) {
                    return loaded;
                }
            }
            if (userService != null && auth.getName() != null) {
                User loaded = userService.findByUsernameOrEmail(auth.getName());
                if (loaded != null) {
                    return loaded;
                }
            }
        }
        HttpSession session = req.getSession(false);
        if (session != null) {
            Object accObj = session.getAttribute(Constant.SESSION_ACCOUNT);
            if (accObj instanceof User acc) {
                if (userService != null && acc.getId() > 0) {
                    User fresh = userService.get(acc.getId());
                    if (fresh != null) {
                        return fresh;
                    }
                }
                return acc;
            }
            Object usernameObj = session.getAttribute(Constant.SESSION_USERNAME);
            if (userService != null && usernameObj instanceof String username && !username.isBlank()) {
                User loaded = userService.get(username);
                if (loaded != null) {
                    return loaded;
                }
            }
        }
        return null;
    }

    public static User resolveCurrentUser(HttpServletRequest req, UserService userService) {
        if (req == null) {
            return null;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        HttpSession session = req.getSession(false);

        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            User resolved = resolveFromAuthentication(req, auth, userService);
            if (resolved != null) {
                return resolved;
            }
        }

        if (session != null) {
            Object accObj = session.getAttribute(Constant.SESSION_ACCOUNT);
            if (accObj instanceof User acc) {
                if (userService != null && acc.getId() > 0) {
                    User fresh = userService.get(acc.getId());
                    if (fresh != null) {
                        syncSession(req, fresh);
                        return fresh;
                    }
                }
                return acc;
            }
            Object usernameObj = session.getAttribute(Constant.SESSION_USERNAME);
            if (userService != null && usernameObj instanceof String username && !username.isBlank()) {
                User loaded = userService.get(username);
                if (loaded != null) {
                    syncSession(req, loaded);
                    return loaded;
                }
            }
        }
        return null;
    }

    private static User resolveFromAuthentication(HttpServletRequest req, Authentication auth, UserService userService) {
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        HttpSession session = req.getSession(false);
        Object principal = auth.getPrincipal();
        if (principal instanceof CustomUserDetails cud) {
            if (userService != null && cud.getId() != null) {
                User loaded = userService.get(cud.getId());
                if (loaded != null) {
                    syncSession(req, loaded);
                    return loaded;
                }
            }
            if (session != null && session.getAttribute(Constant.SESSION_ACCOUNT) instanceof User sessionUser
                    && sessionUser.getId() == cud.getId()) {
                return sessionUser;
            }
        }
        if (userService != null && auth.getName() != null) {
            User loaded = userService.findByUsernameOrEmail(auth.getName());
            if (loaded != null) {
                syncSession(req, loaded);
                return loaded;
            }
        }
        return null;
    }

    public static void syncSession(HttpServletRequest req, User user) {
        if (req == null || user == null) {
            return;
        }
        HttpSession session = req.getSession(true);
        session.setAttribute(Constant.SESSION_ACCOUNT, user);
        session.setAttribute(Constant.SESSION_USERNAME, user.getUserName());
    }

    public static void refreshPrincipal(HttpServletRequest req, User updatedUser) {
        if (req == null || updatedUser == null) {
            return;
        }
        syncSession(req, updatedUser);
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current != null && current.isAuthenticated() && !(current instanceof AnonymousAuthenticationToken)) {
            CustomUserDetails principal = CustomUserDetails.from(updatedUser);
            UsernamePasswordAuthenticationToken newAuth = new UsernamePasswordAuthenticationToken(
                    principal, current.getCredentials(), principal.getAuthorities());
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(newAuth);
            SecurityContextHolder.setContext(context);
            HttpSession session = req.getSession(true);
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        }
    }
}
