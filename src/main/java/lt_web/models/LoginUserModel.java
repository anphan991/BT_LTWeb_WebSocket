package lt_web.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Request body for REST JWT authentication (/auth/login). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginUserModel {
    private String email;
    private String username;
    private String password;

    public String resolveLogin() {
        if (email != null && !email.isBlank()) {
            return email.trim();
        }
        if (username != null && !username.isBlank()) {
            return username.trim();
        }
        return "";
    }
}
