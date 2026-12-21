package lt_web.services;

import java.util.List;
import java.util.Map;
import lt_web.dto.CreateSupportConversationRequest;
import lt_web.dto.SupportConversationDTO;
import lt_web.dto.SupportMessageDTO;
import lt_web.entity.SupportConversationStatus;
import lt_web.entity.SupportMessageType;
import lt_web.entity.User;

public interface SupportChatService {
    SupportConversationDTO createConversation(
            CreateSupportConversationRequest request,
            User actor,
            String sessionGuestToken,
            String contextPath);

    List<SupportConversationDTO> listCustomerConversations(User actor, String guestToken, String contextPath);

    List<SupportConversationDTO> listAgentConversations(
            SupportConversationStatus status,
            String keyword,
            String contextPath);

    SupportConversationDTO getAuthorizedConversation(
            String roomCode,
            User actor,
            String guestToken,
            String contextPath);

    List<SupportMessageDTO> getMessages(
            String roomCode,
            User actor,
            String guestToken,
            String contextPath);

    SupportMessageDTO sendCustomerMessage(
            String roomCode,
            String content,
            SupportMessageType messageType,
            User actor,
            String guestToken,
            String contextPath);

    SupportMessageDTO sendAgentMessage(
            String roomCode,
            String content,
            SupportMessageType messageType,
            User agent,
            String contextPath);

    SupportConversationDTO claimConversation(String roomCode, User agent, String contextPath);

    SupportConversationDTO updateStatus(
            String roomCode,
            SupportConversationStatus status,
            User actor,
            String guestToken,
            String contextPath);

    SupportConversationDTO markAsRead(
            String roomCode,
            boolean asAgent,
            User actor,
            String guestToken,
            String contextPath);

    void deleteConversation(String roomCode, User admin, String contextPath);

    Map<String, Object> getAgentStats();
}
