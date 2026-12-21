package lt_web.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lt_web.entity.User;
import lt_web.repository.UserJpaRepository;
import lt_web.security.CustomUserDetails;
import lt_web.security.CustomUserDetailsService;
import lt_web.security.JwtAuthenticationFilter;
import lt_web.security.LegacyAwarePasswordEncoder;
import lt_web.security.RememberTokenSecurityFilter;
import lt_web.services.RememberMeService;
import lt_web.utils.Constant;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    private final CustomUserDetailsService userDetailsService;
    private final UserJpaRepository userJpaRepository;
    private final RememberMeService rememberMeService;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new LegacyAwarePasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    // Khong tu dong dang ky JwtAuthenticationFilter nhu Servlet filter toan cuc ngoai SecurityFilterChain
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of("http://localhost:*", "http://127.0.0.1:*"));
        configuration.setAllowedMethods(List.of("HEAD", "GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowCredentials(true);
        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Cache-Control",
                "X-Requested-With",
                "X-CSRF-TOKEN",
                "X-Support-Guest-Token"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * Filter chain uu tien 1: Stateless JWT API (/auth/**, /api/**, /users/me, /users/, hoac Bearer requests).
     */
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) throws Exception {
        http
                .securityMatcher(apiRequestMatcher())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers("/admin/user/**", "/dashboard", "/admin/support/**", "/support/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/support/api/agent/**").hasAnyRole("CSKH", "ADMIN")
                        .requestMatchers("/admin/**", "/manager/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers("/users/me", "/users/", "/users", "/api/**", "/support/api/**").authenticated()
                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                        .sessionFixation(fixation -> fixation.none()))
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                handlerExceptionResolver.resolveException(request, response, null, authException))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                handlerExceptionResolver.resolveException(request, response, null, accessDeniedException))
                );

        return http.build();
    }

    /**
     * Filter chain uu tien 2: Ung dung Web Thymeleaf + Session + Remember-Me (BT_SpringSecurity_7).
     */
    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) throws Exception {
        RememberTokenSecurityFilter rememberTokenFilter = new RememberTokenSecurityFilter(rememberMeService);

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .requestCache(cache -> cache.requestCache(securityRequestCache()))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC, DispatcherType.FORWARD).permitAll()
                        .requestMatchers(
                                "/",
                                "/index",
                                "/login",
                                "/login/**",
                                "/logout",
                                "/register",
                                "/verify-otp",
                                "/resend-otp",
                                "/register/resend-otp",
                                "/resend-register-otp",
                                "/forgot-password",
                                "/reset-password",
                                "/access-denied",
                                "/error",
                                "/user/**",
                                "/jwt",
                                "/assets/**",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/uploads/**",
                                "/webjars/**",
                                "/image",
                                "/video-file",
                                "/h2-console/**",
                                "/ws-support/**",
                                "/ws-support-raw/**",
                                "/support",
                                "/support/chat",
                                "/support/api/presence",
                                "/support/api/products",
                                "/support/api/rooms",
                                "/support/api/rooms/**"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/products/{id:[0-9]+}").permitAll()
                        .requestMatchers("/admin/user/**", "/users", "/users/**", "/dashboard", "/admin/support/**", "/support/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/support/desk", "/cskh", "/support/api/agent/**").hasAnyRole("CSKH", "ADMIN")
                        .requestMatchers("/admin/**", "/manager/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers("/home", "/waiting", "/profile", "/products/**", "/video/**", "/categories/**").authenticated()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("username")
                        .passwordParameter("password")
                        .successHandler(authenticationSuccessHandler())
                        .failureHandler(authenticationFailureHandler())
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessHandler(logoutSuccessHandler())
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID", Constant.COOKIE_REMEMBER, Constant.LEGACY_COOKIE_REMEMBER)
                        .permitAll()
                )
                .exceptionHandling(ex -> {
                    AccessDeniedHandlerImpl htmlDeniedHandler = new AccessDeniedHandlerImpl();
                    htmlDeniedHandler.setErrorPage("/access-denied");
                    ex.accessDeniedHandler((request, response, accessDeniedException) -> {
                        String path = stripContextPath(request);
                        if (path.startsWith("/support/api/") || path.startsWith("/api/") || path.startsWith("/auth/")) {
                            handlerExceptionResolver.resolveException(request, response, null, accessDeniedException);
                        } else {
                            htmlDeniedHandler.handle(request, response, accessDeniedException);
                        }
                    });
                })
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**", "/logout", "/ws-support/**", "/ws-support-raw/**"))
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(rememberTokenFilter, AnonymousAuthenticationFilter.class)
                .addFilterAfter(eagerCsrfTokenFilter(), CsrfFilter.class);

        return http.build();
    }

    private RequestMatcher apiRequestMatcher() {
        return request -> {
            String path = stripContextPath(request);
            if (path.startsWith("/assets/") || path.startsWith("/css/") || path.startsWith("/js/")
                    || path.startsWith("/images/") || path.startsWith("/uploads/")
                    || path.startsWith("/webjars/")
                    || path.startsWith("/image") || path.startsWith("/video-file")) {
                return false;
            }
            if (path.startsWith("/auth/") || path.startsWith("/api/")
                    || "/users/me".equals(path) || "/users/".equals(path)) {
                return true;
            }
            String authHeader = request.getHeader("Authorization");
            return authHeader != null && authHeader.startsWith("Bearer ");
        };
    }

    private String stripContextPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri != null && uri.startsWith(ctx)) {
            String stripped = uri.substring(ctx.length());
            return stripped.isEmpty() ? "/" : stripped;
        }
        return uri == null ? "/" : uri;
    }

    // nap token csrf truoc khi thymeleaf render de khong bi loi session sau khi commit buffer
    private OncePerRequestFilter eagerCsrfTokenFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                String path = stripContextPath(request);
                return path.startsWith("/assets/") || path.startsWith("/image") || path.startsWith("/video-file");
            }

            @Override
            protected void doFilterInternal(
                    HttpServletRequest request,
                    HttpServletResponse response,
                    FilterChain filterChain) throws ServletException, IOException {
                CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
                if (csrfToken != null) {
                    csrfToken.getToken();
                }
                filterChain.doFilter(request, response);
            }
        };
    }

    @Bean
    public HttpSessionRequestCache securityRequestCache() {
        HttpSessionRequestCache cache = new HttpSessionRequestCache();
        cache.setRequestMatcher(request -> {
            if (!"GET".equalsIgnoreCase(request.getMethod())) {
                return false;
            }
            if ("XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))) {
                return false;
            }
            String accept = request.getHeader("Accept");
            if (accept == null || !accept.contains("text/html")) {
                return false;
            }
            return isCacheablePagePath(stripContextPath(request));
        });
        return cache;
    }

    @Bean
    public AuthenticationSuccessHandler authenticationSuccessHandler() {
        HttpSessionRequestCache requestCache = securityRequestCache();
        SavedRequestAwareAuthenticationSuccessHandler delegate = new SavedRequestAwareAuthenticationSuccessHandler();
        delegate.setDefaultTargetUrl("/waiting");
        delegate.setAlwaysUseDefaultTargetUrl(false);
        delegate.setRequestCache(requestCache);

        return (request, response, authentication) -> {
            int loggedRoleId = 5;
            Object principalObj = authentication.getPrincipal();
            if (principalObj instanceof CustomUserDetails cud) {
                loggedRoleId = cud.getRoleid();
                User user = userJpaRepository.findById(cud.getId()).orElse(null);
                if (user != null) {
                    loggedRoleId = user.getRoleid();
                    String rawPassword = request.getParameter("password");
                    if (rawPassword != null && !rawPassword.isBlank()
                            && !LegacyAwarePasswordEncoder.isBcrypt(user.getPassWord())) {
                        user.setPassWord(passwordEncoder().encode(rawPassword));
                        userJpaRepository.save(user);
                    }

                    HttpSession session = request.getSession(true);
                    session.setAttribute(Constant.SESSION_ACCOUNT, user);
                    session.setAttribute(Constant.SESSION_USERNAME, user.getUserName());
                    session.removeAttribute("loginDraftUsername");
                    session.removeAttribute("unactivatedEmail");

                    if ("on".equals(request.getParameter("remember"))) {
                        saveRememberCookie(request, response, user);
                    } else {
                        revokeRememberCookie(request, response);
                    }
                }
            }
            SavedRequest saved = requestCache.getRequest(request, response);
            if (saved != null && !isSafeSavedRedirectForRole(saved.getRedirectUrl(), request.getContextPath(), loggedRoleId)) {
                requestCache.removeRequest(request, response);
            }
            delegate.onAuthenticationSuccess(request, response, authentication);
        };
    }

    private static boolean isCacheablePagePath(String path) {
        if (path == null || path.isBlank()) {
            return true;
        }
        return !path.startsWith("/error")
                && !path.startsWith("/ws-support")
                && !path.startsWith("/support/api/")
                && !path.startsWith("/api/")
                && !path.startsWith("/auth/")
                && !path.startsWith("/assets/")
                && !path.startsWith("/css/")
                && !path.startsWith("/js/")
                && !path.startsWith("/images/")
                && !path.startsWith("/uploads/")
                && !path.startsWith("/webjars/")
                && !path.startsWith("/image")
                && !path.startsWith("/video-file")
                && !path.startsWith("/.well-known")
                && !"/favicon.ico".equals(path)
                && !"/access-denied".equals(path)
                && !"/login".equals(path)
                && !"/logout".equals(path)
                && !"/waiting".equals(path);
    }

    private static boolean isSafeSavedRedirectForRole(String redirectUrl, String contextPath, int roleid) {
        if (redirectUrl == null || redirectUrl.isBlank()) {
            return false;
        }
        String path;
        try {
            path = URI.create(redirectUrl).getPath();
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (path == null) {
            return false;
        }
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        if (path.isEmpty()) {
            path = "/";
        }
        if (!isCacheablePagePath(path)) {
            return false;
        }
        if (path.startsWith("/admin/user")
                || path.startsWith("/users")
                || "/dashboard".equals(path)
                || path.startsWith("/admin/support")) {
            return roleid == 1;
        }
        if (path.startsWith("/admin") || path.startsWith("/manager")) {
            return roleid == 1 || roleid == 2;
        }
        if (path.startsWith("/support/desk") || "/cskh".equals(path)) {
            return roleid == 1 || roleid == 4;
        }
        return true;
    }

    @Bean
    public AuthenticationFailureHandler authenticationFailureHandler() {
        return (request, response, exception) -> {
            String submitted = request.getParameter("username");
            String trimmed = submitted == null ? "" : submitted.trim();
            HttpSession session = request.getSession(true);
            session.setAttribute("loginDraftUsername", trimmed);
            session.removeAttribute("unactivatedEmail");

            if (exception instanceof DisabledException && !trimmed.isEmpty()) {
                List<User> matches = userJpaRepository.findByLoginWithRole(trimmed);
                if (!matches.isEmpty() && matches.get(0).getEmail() != null && !matches.get(0).getEmail().isBlank()) {
                    session.setAttribute("unactivatedEmail", matches.get(0).getEmail());
                    response.sendRedirect(request.getContextPath() + "/login?unactivated=true");
                    return;
                }
            }
            response.sendRedirect(request.getContextPath() + "/login?error=true");
        };
    }

    @Bean
    public LogoutSuccessHandler logoutSuccessHandler() {
        return (request, response, authentication) -> {
            revokeRememberCookie(request, response);
            response.sendRedirect(request.getContextPath() + "/login?signedOut=1");
        };
    }

    private void saveRememberCookie(HttpServletRequest request, HttpServletResponse response, User user) {
        String rawToken = rememberMeService.issue(user);
        Cookie cookie = new Cookie(Constant.COOKIE_REMEMBER, rawToken);
        cookie.setMaxAge(RememberMeService.COOKIE_MAX_AGE_SECONDS);
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setSecure(request.isSecure());
        cookie.setAttribute("SameSite", "Lax");
        response.addCookie(cookie);
    }

    private void revokeRememberCookie(HttpServletRequest request, HttpServletResponse response) {
        String rawToken = getCookieValue(request, Constant.COOKIE_REMEMBER);
        if (rawToken != null && !rawToken.isBlank()) {
            try {
                rememberMeService.revoke(rawToken);
            } catch (Exception ignored) {
            }
        }
        clearCookie(response, Constant.COOKIE_REMEMBER);
        clearCookie(response, Constant.LEGACY_COOKIE_REMEMBER);
    }

    private void clearCookie(HttpServletResponse response, String name) {
        Cookie cookie = new Cookie(name, "");
        cookie.setMaxAge(0);
        cookie.setPath("/");
        response.addCookie(cookie);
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
}
