package lt_web.services;

import lt_web.dto.RegisterDTO;
import lt_web.models.LoginModel;

/**
 * Nghiệp vụ đăng ký, kích hoạt OTP, quên/đặt lại mật khẩu và kiểm tra đăng nhập.
 */
public interface AuthService {
    void register(RegisterDTO dto);

    boolean verifyRegister(String email, String otp);

    void forgotPassword(String email);

    boolean verifyResetOtp(String email, String otp);

    void resetPassword(String email, String password);

    boolean isValid(LoginModel login);
}
