package lt_web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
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
public class CreateSupportConversationRequest {
    @Size(max = 120, message = "Tên khách hàng không được vượt quá 120 ký tự.")
    private String customerName;

    @Email(message = "Email không hợp lệ.")
    @Size(max = 150, message = "Email không được vượt quá 150 ký tự.")
    private String customerEmail;

    @Size(max = 64)
    private String guestToken;

    @Size(max = 80, message = "Chủ đề không được vượt quá 80 ký tự.")
    private String topic;

    @Size(max = 200, message = "Tiêu đề không được vượt quá 200 ký tự.")
    private String subject;

    @Size(max = 2000, message = "Nội dung tin nhắn không được vượt quá 2000 ký tự.")
    private String initialMessage;

    private Long productId;
}
