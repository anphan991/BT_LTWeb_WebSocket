package lt_web.dto;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lt_web.entity.SupportConversationStatus;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportConversationDTO {
    private Long id;
    private String roomCode;
    private Integer customerId;
    private String customerUsername;
    private String customerName;
    private String customerEmail;
    private String customerAvatar;
    private boolean guest;
    private String guestToken;
    private Integer assignedAgentId;
    private String assignedAgentName;
    private String assignedAgentUsername;
    private String topic;
    private String subject;
    private Long productId;
    private String productName;
    private SupportConversationStatus status;
    private String statusLabel;
    private int unreadForAgent;
    private int unreadForCustomer;
    private String lastMessagePreview;
    private LocalDateTime lastMessageAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
