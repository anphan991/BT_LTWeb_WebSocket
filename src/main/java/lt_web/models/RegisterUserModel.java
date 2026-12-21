package lt_web.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Request body for REST user signup (/auth/signup). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterUserModel {
    private String email;
    private String password;
    private String fullName;
    private String username;
    private String phone;
}
