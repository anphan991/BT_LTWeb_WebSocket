package lt_web.controllers;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import lt_web.config.WebSocketConfig;
import lt_web.dto.SupportConversationDTO;
import lt_web.dto.SupportSendMessagePayload;
import lt_web.dto.SupportTypingPayload;
import lt_web.entity.SupportSenderRole;
import lt_web.entity.User;
import lt_web.services.SupportChatService;
import lt_web.services.UserService;
import lt_web.services.impl.SupportChatServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class SupportWebSocketController {
    private static final Logger LOGGER = LoggerFactory.getLogger(SupportWebSocketController.class);

    private final SupportChatService supportChatService;
    private final UserService userService;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/support.send")
    public void sendCustomerMessage(
            @Payload SupportSendMessagePayload payload,
            SimpMessageHeaderAccessor headerAccessor) {
        if (payload == null) {
            throw new IllegalArgumentException("Payload tin nhắn không hợp lệ.");
        }
        User actor = resolveWsUser(headerAccessor);
        String guestToken = resolveGuestToken(payload.getGuestToken(), headerAccessor);
        String contextPath = resolveContextPath(headerAccessor);
        supportChatService.sendCustomerMessage(
                payload.getRoomCode(),
                payload.getContent(),
                payload.getMessageType(),
                actor,
                guestToken,
                contextPath);
    }

    @MessageMapping("/support.agent.send")
    public void sendAgentMessage(
            @Payload SupportSendMessagePayload payload,
            SimpMessageHeaderAccessor headerAccessor) {
        if (payload == null) {
            throw new IllegalArgumentException("Payload tin nhắn nhân viên không hợp lệ.");
        }
        User agent = resolveWsUser(headerAccessor);
        String contextPath = resolveContextPath(headerAccessor);
        supportChatService.sendAgentMessage(
                payload.getRoomCode(),
                payload.getContent(),
                payload.getMessageType(),
                agent,
                contextPath);
    }

    @MessageMapping("/support.typing")
    public void handleTyping(
            @Payload SupportTypingPayload payload,
            SimpMessageHeaderAccessor headerAccessor) {
        if (payload == null || payload.getRoomCode() == null || payload.getRoomCode().isBlank()) {
            return;
        }
        User actor = resolveWsUser(headerAccessor);
        String guestToken = resolveGuestToken(payload.getGuestToken(), headerAccessor);
        String contextPath = resolveContextPath(headerAccessor);

        SupportConversationDTO room = supportChatService.getAuthorizedConversation(
                payload.getRoomCode(),
                actor,
                guestToken,
                contextPath);

        boolean asAgent = SupportChatServiceImpl.isSupportStaff(actor)
                && payload.getSenderRole() == SupportSenderRole.AGENT;
        SupportSenderRole role = asAgent ? SupportSenderRole.AGENT : SupportSenderRole.CUSTOMER;
        String senderName = actor != null
                ? ((actor.getFullName() != null && !actor.getFullName().isBlank())
                        ? actor.getFullName()
                        : actor.getUserName())
                : room.getCustomerName();

        SupportTypingPayload outbound = SupportTypingPayload.builder()
                .roomCode(room.getRoomCode())
                .senderRole(role)
                .senderName(senderName)
                .typing(payload.isTyping())
                .build();
        messagingTemplate.convertAndSend("/topic/support.room." + room.getRoomCode() + ".typing", outbound);
    }

    @MessageExceptionHandler
    @SendToUser("/queue/errors")
    public Map<String, String> handleException(Exception ex) {
        LOGGER.warn("WebSocket support chat error: {}", ex.getMessage());
        return Map.of("error", ex.getMessage() != null ? ex.getMessage() : "Không thể xử lý tin nhắn WebSocket.");
    }

    private User resolveWsUser(SimpMessageHeaderAccessor accessor) {
        if (accessor == null) {
            return null;
        }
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

    private String resolveGuestToken(String payloadToken, SimpMessageHeaderAccessor accessor) {
        if (payloadToken != null && !payloadToken.isBlank()) {
            return payloadToken.trim();
        }
        if (accessor != null && accessor.getSessionAttributes() != null) {
            Object attr = accessor.getSessionAttributes().get(WebSocketConfig.WS_GUEST_TOKEN);
            if (attr instanceof String s && !s.isBlank()) {
                return s.trim();
            }
        }
        return null;
    }

    private String resolveContextPath(SimpMessageHeaderAccessor accessor) {
        if (accessor != null && accessor.getSessionAttributes() != null) {
            Object ctx = accessor.getSessionAttributes().get(WebSocketConfig.WS_CONTEXT_PATH);
            if (ctx instanceof String s) {
                return s;
            }
        }
        return "";
    }
}
