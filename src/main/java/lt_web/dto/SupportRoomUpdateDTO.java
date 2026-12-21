package lt_web.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportRoomUpdateDTO {
    private SupportConversationDTO conversation;
    private SupportMessageDTO message;
    private String deletedRoomCode;
}
