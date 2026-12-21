package lt_web.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lt_web.entity.User;
import lt_web.security.CustomUserDetails;
import lt_web.security.SecurityUtils;
import lt_web.services.JwtService;
import lt_web.services.UserService;
import lt_web.utils.Constant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    public static final String WS_USER_ID = "WS_USER_ID";
    public static final String WS_USERNAME = "WS_USERNAME";
    public static final String WS_ROLE_ID = "WS_ROLE_ID";
    public static final String WS_GUEST_TOKEN = "WS_GUEST_TOKEN";
    public static final String WS_CONTEXT_PATH = "WS_CONTEXT_PATH";

    private final UserService userService;
    private final JwtService jwtService;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws-support")
                .setAllowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*")
                .addInterceptors(supportHandshakeInterceptor())
                .setHandshakeHandler(supportHandshakeHandler())
                .withSockJS();

        registry.addEndpoint("/ws-support-raw")
                .setAllowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*")
                .addInterceptors(supportHandshakeInterceptor())
                .setHandshakeHandler(supportHandshakeHandler());
    }

    @Bean
    public HandshakeInterceptor supportHandshakeInterceptor() {
        return new HandshakeInterceptor() {
            @Override
            public boolean beforeHandshake(
                    ServerHttpRequest request,
                    ServerHttpResponse response,
                    WebSocketHandler wsHandler,
                    Map<String, Object> attributes) {
                if (request instanceof ServletServerHttpRequest servletRequest) {
                    HttpServletRequest httpReq = servletRequest.getServletRequest();
                    attributes.put(WS_CONTEXT_PATH, httpReq.getContextPath() == null ? "" : httpReq.getContextPath());

                    User currentUser = resolveUserFromWsToken(httpReq.getParameter("wsToken"));
                    if (currentUser == null) {
                        currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(httpReq, userService);
                    }
                    if (currentUser != null) {
                        attributes.put(WS_USER_ID, currentUser.getId());
                        attributes.put(WS_USERNAME, currentUser.getUserName());
                        attributes.put(WS_ROLE_ID, currentUser.getRoleid());
                    }

                    HttpSession session = httpReq.getSession(false);
                    if (session != null) {
                        Object guestObj = session.getAttribute(Constant.SESSION_SUPPORT_GUEST_TOKEN);
                        if (guestObj instanceof String token && !token.isBlank()) {
                            attributes.put(WS_GUEST_TOKEN, token.trim());
                        }
                    }

                    String queryGuestToken = httpReq.getParameter("guestToken");
                    if (!attributes.containsKey(WS_GUEST_TOKEN)
                            && queryGuestToken != null && !queryGuestToken.isBlank()) {
                        attributes.put(WS_GUEST_TOKEN, queryGuestToken.trim());
                    }
                }
                return true;
            }

            @Override
            public void afterHandshake(
                    ServerHttpRequest request,
                    ServerHttpResponse response,
                    WebSocketHandler wsHandler,
                    Exception exception) {
                // no-op
            }
        };
    }

    @Bean
    public DefaultHandshakeHandler supportHandshakeHandler() {
        return new DefaultHandshakeHandler() {
            @Override
            protected Principal determineUser(
                    ServerHttpRequest request,
                    WebSocketHandler wsHandler,
                    Map<String, Object> attributes) {
                Object usernameObj = attributes.get(WS_USERNAME);
                if (usernameObj instanceof String username && !username.isBlank()) {
                    return () -> username;
                }
                Object guestObj = attributes.get(WS_GUEST_TOKEN);
                if (guestObj instanceof String guest && !guest.isBlank()) {
                    return () -> "guest:" + guest;
                }
                return () -> "guest:" + UUID.randomUUID();
            }
        };
    }

    private User resolveUserFromWsToken(String wsToken) {
        if (wsToken == null || wsToken.isBlank()) {
            return null;
        }
        try {
            String trimmed = wsToken.trim();
            String username = jwtService.extractUsername(trimmed);
            if (username == null || username.isBlank()) {
                return null;
            }
            User found = userService.findByUsernameOrEmail(username);
            if (found != null && found.isEnabled()
                    && jwtService.isTokenValid(trimmed, CustomUserDetails.from(found))) {
                return found;
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
