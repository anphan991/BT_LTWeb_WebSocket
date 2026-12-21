package lt_web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lt_web.entity.SupportMessageType;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportSendMessagePayload {
    @NotBlank(message = "Mã phòng hỗ trợ không được để trống.")
    @Size(max = 32)
    private String roomCode;

    @NotBlank(message = "Nội dung tin nhắn không được để trống.")
    @Size(max = 2000, message = "Tin nhắn tối đa 2000 ký tự.")
    private String content;

    private SupportMessageType messageType;

    @Size(max = 64)
    private String guestToken;
}
