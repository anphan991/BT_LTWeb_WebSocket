package lt_web.config;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lt_web.entity.User;
import lt_web.security.SecurityUtils;
import lt_web.services.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalTemplateAdvice {
    public static final String DEFAULT_STUDENT_NAME = "Phan Khánh An";
    public static final String DEFAULT_STUDENT_ID = "24162004";
    public static final String DEFAULT_STUDENT_AVATAR =
            "https://res.cloudinary.com/kq2mzdc4/image/upload/v1795145414/shopmvc/avatars/uxqndjavdh4hnjufndbo.jpg";

    private final UserService userService;

    @Autowired
    public GlobalTemplateAdvice(UserService userService) {
        this.userService = userService;
    }

    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            String stripped = uri.substring(ctx.length());
            return stripped.isEmpty() ? "/" : stripped;
        }
        return (uri == null || uri.isEmpty()) ? "/" : uri;
    }

    @ModelAttribute("studentName")
    public String studentName() {
        return DEFAULT_STUDENT_NAME;
    }

    @ModelAttribute("studentId")
    public String studentId() {
        return DEFAULT_STUDENT_ID;
    }

    @ModelAttribute("currentUser")
    public User currentUser(HttpServletRequest request) {
        if (isApiOrStatelessRequest(request)) {
            return null;
        }
        return SecurityUtils.resolveCurrentUser(request, userService);
    }

    @ModelAttribute("headerAvatarUrl")
    public String headerAvatarUrl(HttpServletRequest request) {
        if (isApiOrStatelessRequest(request)) {
            return null;
        }
        User account = SecurityUtils.resolveCurrentUser(request, userService);
        if (account != null) {
            String resolved = resolveAvatarUrl(request.getContextPath(), account.getAvatar());
            if (resolved != null) {
                return resolved;
            }
            if (isAdminUser(account)) {
                return resolveAdminAvatarUrl(request.getContextPath(), account);
            }
            return null;
        }
        return null;
    }

    @ModelAttribute("adminAvatarUrl")
    public String adminAvatarUrl(HttpServletRequest request) {
        if (isApiOrStatelessRequest(request)) {
            return null;
        }
        User account = SecurityUtils.resolveCurrentUser(request, userService);
        User adminSession = isAdminUser(account) ? account : null;
        return resolveAdminAvatarUrl(request.getContextPath(), adminSession);
    }

    // Tranh tao hoac dong bo HttpSession khi phuc vu endpoint JSON / stateless Bearer
    private boolean isApiOrStatelessRequest(HttpServletRequest request) {
        if (request == null) {
            return true;
        }
        String path = currentPath(request);
        if (path.startsWith("/support/api/")
                || path.startsWith("/api/")
                || path.startsWith("/auth/")
                || path.startsWith("/ws-support")
                || path.startsWith("/assets/")
                || path.startsWith("/image")
                || path.startsWith("/video-file")) {
            return true;
        }
        String authHeader = request.getHeader("Authorization");
        return authHeader != null && authHeader.startsWith("Bearer ");
    }

    private boolean isAdminUser(User user) {
        return user != null && user.getRoleid() == 1;
    }

    private String resolveAdminAvatarUrl(String contextPath, User adminSession) {
        if (adminSession != null) {
            String fromSession = resolveAvatarUrl(contextPath, adminSession.getAvatar());
            if (fromSession != null) {
                return fromSession;
            }
        }
        try {
            User admin = userService.get("admin");
            if (admin != null) {
                String resolved = resolveAvatarUrl(contextPath, admin.getAvatar());
                if (resolved != null) {
                    return resolved;
                }
            }
        } catch (Exception ignored) {
        }
        return DEFAULT_STUDENT_AVATAR;
    }

    private String resolveAvatarUrl(String contextPath, String avatar) {
        if (avatar == null || avatar.isBlank()) {
            return null;
        }
        String trimmed = avatar.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String prefix = contextPath == null ? "" : contextPath;
        return prefix + "/image?fname=" + URLEncoder.encode(trimmed, StandardCharsets.UTF_8);
    }
}
