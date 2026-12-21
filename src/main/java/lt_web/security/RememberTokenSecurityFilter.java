package lt_web.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import lt_web.entity.User;
import lt_web.services.RememberMeService;
import lt_web.utils.Constant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

// tu dong khoi phuc authentication va session tu remember_token cookie
public class RememberTokenSecurityFilter extends OncePerRequestFilter {
    private static final Logger LOGGER = LoggerFactory.getLogger(RememberTokenSecurityFilter.class);

    private final RememberMeService rememberMeService;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();

    public RememberTokenSecurityFilter(RememberMeService rememberMeService) {
        this.rememberMeService = rememberMeService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws ServletException, IOException {
        if (!isStaticResource(req) && !isLogoutOrSignedOutRequest(req)) {
            Authentication existingAuth = SecurityContextHolder.getContext().getAuthentication();
            boolean hasAuthenticatedUser = existingAuth != null
                    && existingAuth.isAuthenticated()
                    && !(existingAuth instanceof AnonymousAuthenticationToken);

            if (!hasAuthenticatedUser) {
                try {
                    User account = rememberMeService.authenticate(getCookieValue(req, Constant.COOKIE_REMEMBER));
                    if (account != null && account.isEnabled()) {
                        CustomUserDetails principal = CustomUserDetails.from(account);
                        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                                principal, null, principal.getAuthorities());
                        SecurityContext context = SecurityContextHolder.createEmptyContext();
                        context.setAuthentication(auth);
                        SecurityContextHolder.setContext(context);
                        securityContextRepository.saveContext(context, req, resp);

                        HttpSession session = req.getSession(true);
                        session.setAttribute(Constant.SESSION_ACCOUNT, account);
                        session.setAttribute(Constant.SESSION_USERNAME, account.getUserName());
                    }
                } catch (Exception ex) {
                    LOGGER.debug("Bo qua loi xac thuc remember_token", ex);
                }
            }
        }
        chain.doFilter(req, resp);
    }

    private boolean isLogoutOrSignedOutRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri != null && uri.endsWith("/logout")) {
            return true;
        }
        return request.getParameter("signedOut") != null || request.getParameter("logout") != null;
    }

    private String getCookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private boolean isStaticResource(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.endsWith(".css") || uri.endsWith(".js") || uri.endsWith(".svg")
                || uri.endsWith(".png") || uri.endsWith(".jpg") || uri.endsWith(".jpeg")
                || uri.endsWith(".gif") || uri.endsWith(".webp") || uri.endsWith(".ico");
    }
}
