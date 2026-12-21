package lt_web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LoginDTO {
    @NotBlank(message = "Username hoặc email không được để trống.")
    private String login;

    @NotBlank(message = "Mật khẩu không được để trống.")
    @Size(min = 6, max = 100, message = "Mật khẩu phải từ 6 đến 100 ký tự.")
    private String password;

    private boolean remember;

    /**
     * Trả về chuỗi đăng nhập cho các biểu mẫu dùng tên trường {@code username}.
     */
    public String getUsername() {
        return login;
    }

    /**
     * Gán chuỗi đăng nhập qua thuộc tính {@code username} tương thích form chuẩn Spring Security.
     */
    public void setUsername(String username) {
        this.login = username;
    }
}
