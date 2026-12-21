package lt_web.services.impl;

import lombok.RequiredArgsConstructor;
import lt_web.dto.RegisterDTO;
import lt_web.entity.Role;
import lt_web.entity.User;
import lt_web.models.LoginModel;
import lt_web.repository.RoleRepository;
import lt_web.repository.UserJpaRepository;
import lt_web.services.AuthService;
import lt_web.services.OtpService;
import lt_web.services.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Triển khai nghiệp vụ xác thực, đăng ký kèm OTP, quên mật khẩu và kiểm tra thông tin đăng nhập.
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UserService userService;
    private final UserJpaRepository userJpaRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final OtpService otpService;

    @Override
    @Transactional
    public void register(RegisterDTO dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Thông tin đăng ký không hợp lệ.");
        }
        String username = dto.getUsername() == null ? "" : dto.getUsername().trim();
        String email = dto.getEmail() == null ? "" : dto.getEmail().trim().toLowerCase();
        if (userJpaRepository.existsByUserName(username)) {
            throw new IllegalArgumentException("Username đã tồn tại");
        }
        if (userJpaRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email đã tồn tại");
        }
        if (dto.getPassword() == null || !dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new IllegalArgumentException("Mật khẩu xác nhận không đúng");
        }

        Role role = roleRepository.findByNameIgnoreCase("USER")
                .or(() -> roleRepository.findByNameIgnoreCase("ROLE_USER"))
                .orElseThrow(() -> new IllegalStateException("Chưa có ROLE_USER"));

        User user = new User();
        user.setUserName(username);
        user.setEmail(email);
        user.setPassWord(passwordEncoder.encode(dto.getPassword()));
        user.setFullName(dto.getFullName() == null ? username : dto.getFullName().trim());
        user.setPhone(dto.getPhone() == null ? null : dto.getPhone().trim());
        user.setEnabled(false);
        user.setRole(role);

        userJpaRepository.save(user);
        otpService.generateAndSendActivationOtp(email, user.getFullName());
    }

    @Override
    @Transactional
    public boolean verifyRegister(String email, String otp) {
        if (email == null || email.isBlank()) {
            return false;
        }
        boolean verified = otpService.verifyActivationOtp(email, otp);
        if (!verified) {
            return false;
        }
        return userService.activateUser(email);
    }

    @Override
    @Transactional
    public void forgotPassword(String email) {
        User user = userService.findByEmail(email);
        if (user == null) {
            throw new IllegalArgumentException("Email không tồn tại");
        }
        otpService.generateAndSendForgotPasswordOtp(user.getEmail(), user.getFullName());
    }

    @Override
    public boolean verifyResetOtp(String email, String otp) {
        return otpService.verifyForgotPasswordOtp(email, otp);
    }

    @Override
    @Transactional
    public void resetPassword(String email, String password) {
        if (!userService.resetPassword(email, password)) {
            throw new IllegalArgumentException("Email không tồn tại");
        }
    }

    @Override
    public boolean isValid(LoginModel login) {
        if (login == null) {
            return false;
        }
        return userService.login(login.username(), login.password()) != null;
    }
}
