package lt_web.services;

import java.sql.Date;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lt_web.entity.Role;
import lt_web.entity.User;
import lt_web.models.LoginUserModel;
import lt_web.models.RegisterUserModel;
import lt_web.repository.RoleRepository;
import lt_web.repository.UserJpaRepository;
import lt_web.utils.ValidationUtil;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Service xu ly dang ky va xac thuc REST cho JWT (/auth/signup, /auth/login). */
@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private final UserJpaRepository userJpaRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public User signup(RegisterUserModel input) {
        if (input == null) {
            throw new IllegalArgumentException("Thông tin đăng ký không hợp lệ.");
        }
        String email = trimToEmpty(input.getEmail()).toLowerCase(Locale.ROOT);
        String fullName = trimToEmpty(input.getFullName());
        String password = input.getPassword();
        String requestedUsername = trimToEmpty(input.getUsername());
        String phone = trimToEmpty(input.getPhone());

        if (email.isEmpty() || !ValidationUtil.isValidEmail(email)) {
            throw new IllegalArgumentException("Địa chỉ email không hợp lệ.");
        }
        if (fullName.length() < 2 || fullName.length() > 100) {
            throw new IllegalArgumentException("Họ và tên phải từ 2 đến 100 ký tự.");
        }
        if (password == null || !ValidationUtil.isValidPassword(password)) {
            throw new IllegalArgumentException("Mật khẩu phải từ 6 đến 100 ký tự.");
        }
        if (!phone.isEmpty() && !ValidationUtil.isValidPhone(phone)) {
            throw new IllegalArgumentException("Số điện thoại không hợp lệ.");
        }
        if (!userJpaRepository.findByNormalizedEmail(email).isEmpty() || userJpaRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email đã tồn tại trong hệ thống.");
        }

        String username = resolveUniqueUsername(requestedUsername, email);
        Role userRole = roleRepository.findByNameIgnoreCase("USER")
                .or(() -> roleRepository.findByNameIgnoreCase("ROLE_USER"))
                .orElseGet(() -> roleRepository.save(new Role("USER")));

        User user = new User();
        user.setUserName(username);
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPassWord(passwordEncoder.encode(password));
        user.setPhone(phone.isEmpty() ? null : phone);
        user.setAvatar("default-men.svg");
        user.setRole(userRole);
        user.setRoleid(5);
        user.setStatus(1);
        user.setCreatedDate(new Date(System.currentTimeMillis()));
        user.setCreatedAt(LocalDateTime.now());

        return userJpaRepository.save(user);
    }

    @Transactional(readOnly = true)
    public User authenticate(LoginUserModel input) {
        if (input == null || input.resolveLogin().isEmpty() || input.getPassword() == null || input.getPassword().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập email/username và mật khẩu.");
        }
        String login = input.resolveLogin();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(login, input.getPassword())
        );

        List<User> matches = userJpaRepository.findByLoginWithRole(login);
        if (matches.isEmpty()) {
            throw new UsernameNotFoundException("Không tìm thấy tài khoản: " + login);
        }
        return matches.get(0);
    }

    private String resolveUniqueUsername(String requestedUsername, String email) {
        if (!requestedUsername.isEmpty()) {
            if (!ValidationUtil.isValidUsername(requestedUsername)) {
                throw new IllegalArgumentException("Username từ 3-50 ký tự, chỉ gồm chữ, số, '.', '_' hoặc '-'.");
            }
            if (userJpaRepository.existsByUserName(requestedUsername)
                    || userJpaRepository.findFirstByUserNameIgnoreCase(requestedUsername).isPresent()) {
                throw new IllegalArgumentException("Username đã tồn tại trong hệ thống.");
            }
            return requestedUsername;
        }

        String localPart = email.split("@", 2)[0]
                .replaceAll("[^A-Za-z0-9._-]", "");
        if (localPart.length() < 3) {
            localPart = "user_" + localPart;
        }
        if (localPart.length() > 40) {
            localPart = localPart.substring(0, 40);
        }

        String candidate = localPart;
        int suffix = 1;
        while (userJpaRepository.existsByUserName(candidate)
                || userJpaRepository.findFirstByUserNameIgnoreCase(candidate).isPresent()) {
            candidate = localPart + "_" + suffix++;
        }
        return candidate;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
