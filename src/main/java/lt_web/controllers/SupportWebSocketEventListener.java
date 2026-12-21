package lt_web.controllers;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import lt_web.config.WebSocketConfig;
import lt_web.entity.User;
import lt_web.services.SupportPresenceService;
import lt_web.services.UserService;
import lt_web.services.impl.SupportChatServiceImpl;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

@Component
@RequiredArgsConstructor
public class SupportWebSocketEventListener {
    private final SupportPresenceService presenceService;
    private final UserService userService;
    private final SimpMessagingTemplate messagingTemplate;

    @EventListener
    public void handleSessionSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String destination = accessor.getDestination();
        if (!"/topic/support.agents".equals(destination)) {
            return;
        }
        User user = resolveUser(accessor);
        if (SupportChatServiceImpl.isSupportStaff(user)) {
            presenceService.markAgentConnected(accessor.getSessionId(), user);
            messagingTemplate.convertAndSend("/topic/support.presence", presenceService.getPresence());
        }
    }

    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        if (presenceService.markSessionDisconnected(event.getSessionId())) {
            messagingTemplate.convertAndSend("/topic/support.presence", presenceService.getPresence());
        }
    }

    private User resolveUser(StompHeaderAccessor accessor) {
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs != null && attrs.get(WebSocketConfig.WS_USER_ID) instanceof Integer userId) {
            User found = userService.get(userId);
            if (found != null) {
                return found;
            }
        }
        if (accessor.getUser() != null && accessor.getUser().getName() != null) {
            String name = accessor.getUser().getName();
            if (!name.startsWith("guest:")) {
                return userService.findByUsernameOrEmail(name);
            }
        }
        return null;
    }
}
