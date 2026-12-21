package lt_web.dto;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lt_web.entity.SupportMessageType;
import lt_web.entity.SupportSenderRole;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportMessageDTO {
    private Long id;
    private String roomCode;
    private Integer senderUserId;
    private String senderUsername;
    private SupportSenderRole senderRole;
    private String senderName;
    private String senderAvatar;
    private SupportMessageType messageType;
    private String content;
    private LocalDateTime createdAt;
}
