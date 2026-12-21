package lt_web.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lt_web.entity.SupportSenderRole;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportTypingPayload {
    private String roomCode;
    private SupportSenderRole senderRole;
    private String senderName;
    private boolean typing;
    private String guestToken;
}
