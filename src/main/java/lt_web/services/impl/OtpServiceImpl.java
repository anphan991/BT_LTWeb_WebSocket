package lt_web.services.impl;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import lt_web.entity.OtpToken;
import lt_web.repository.IOtpRepository;
import lt_web.repository.impl.OtpRepository;
import lt_web.services.EmailService;
import lt_web.services.OtpService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tạo, băm lưu trữ và xác thực mã OTP theo thời hạn 5 phút và giới hạn tối đa 5 lần nhập sai.
 */
@Service
@Transactional
public class OtpServiceImpl implements OtpService {
    public static final int EXPIRY_MINUTES = 5;
    public static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final IOtpRepository otpRepo;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;

    public OtpServiceImpl() {
        this(new OtpRepository(), new EmailServiceImpl(), new BCryptPasswordEncoder());
    }

    public OtpServiceImpl(IOtpRepository otpRepo, EmailService emailService) {
        this(otpRepo, emailService, new BCryptPasswordEncoder());
    }

    @Autowired
    public OtpServiceImpl(IOtpRepository otpRepo, EmailService emailService, PasswordEncoder passwordEncoder) {
        this.otpRepo = otpRepo;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder != null ? passwordEncoder : new BCryptPasswordEncoder();
    }

    @Override
    public String generateAndSendActivationOtp(String email, String fullName) {
        String code = createHashedToken(email, OtpToken.TYPE_ACTIVATION);
        if (code != null) {
            emailService.sendActivationOtp(normalizeEmail(email), fullName, code);
        }
        return code;
    }

    @Override
    public String generateAndSendForgotPasswordOtp(String email, String fullName) {
        String code = createHashedToken(email, OtpToken.TYPE_FORGOT_PASSWORD);
        if (code != null) {
            emailService.sendForgotPasswordOtp(normalizeEmail(email), fullName, code);
        }
        return code;
    }

    @Override
    public String generateAndSendEmailChangeOtp(String newEmail, String fullName) {
        String code = createHashedToken(newEmail, OtpToken.TYPE_EMAIL_CHANGE);
        if (code != null) {
            emailService.sendEmailChangeOtp(normalizeEmail(newEmail), fullName, code);
        }
        return code;
    }

    @Override
    public boolean verifyActivationOtp(String email, String otpCode) {
        return verify(email, OtpToken.TYPE_ACTIVATION, otpCode);
    }

    @Override
    public boolean verifyForgotPasswordOtp(String email, String otpCode) {
        return verify(email, OtpToken.TYPE_FORGOT_PASSWORD, otpCode);
    }

    @Override
    public boolean verifyEmailChangeOtp(String newEmail, String otpCode) {
        return verify(newEmail, OtpToken.TYPE_EMAIL_CHANGE, otpCode);
    }

    @Override
    public boolean resendOtp(String email, String otpType, String fullName) {
        if (email == null || email.isBlank() || otpType == null) {
            return false;
        }
        if (OtpToken.TYPE_ACTIVATION.equalsIgnoreCase(otpType)
                || OtpToken.TYPE_REGISTER.equalsIgnoreCase(otpType)) {
            generateAndSendActivationOtp(email, fullName);
            return true;
        } else if (OtpToken.TYPE_FORGOT_PASSWORD.equalsIgnoreCase(otpType)
                || OtpToken.TYPE_RESET_PASSWORD.equalsIgnoreCase(otpType)) {
            generateAndSendForgotPasswordOtp(email, fullName);
            return true;
        } else if (OtpToken.TYPE_EMAIL_CHANGE.equalsIgnoreCase(otpType)) {
            generateAndSendEmailChangeOtp(email, fullName);
            return true;
        }
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public OtpToken getLatestValidOtp(String email, String otpType) {
        if (email == null || email.isBlank() || otpType == null) {
            return null;
        }
        return otpRepo.findLatestValid(normalizeEmail(email), otpType, LocalDateTime.now());
    }

    private String createHashedToken(String email, String otpType) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null) {
            return null;
        }
        String code = generateNumericOtp(6);
        String hashedCode = passwordEncoder.encode(code);
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(EXPIRY_MINUTES);

        otpRepo.invalidatePrevious(normalizedEmail, otpType);
        OtpToken token = new OtpToken(normalizedEmail, hashedCode, otpType, expiresAt);
        otpRepo.create(token);
        return code;
    }

    private boolean verify(String email, String otpType, String otpCode) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null || otpCode == null || otpCode.isBlank()) {
            return false;
        }
        OtpToken token = otpRepo.findLatestValid(normalizedEmail, otpType, LocalDateTime.now());
        if (token == null || token.isUsed() || token.isExpired() || token.getAttempts() >= MAX_ATTEMPTS) {
            return false;
        }

        int nextAttempts = token.getAttempts() + 1;
        token.setAttempts(nextAttempts);
        otpRepo.updateAttempts(token.getId(), nextAttempts);

        String trimmedOtp = otpCode.trim();
        String storedHash = token.getOtpHash() != null && !token.getOtpHash().isBlank()
                ? token.getOtpHash()
                : token.getOtpCode();
        boolean matched = isHashedOtp(storedHash)
                ? passwordEncoder.matches(trimmedOtp, storedHash)
                : trimmedOtp.equals(storedHash);

        if (!matched) {
            if (token.getAttempts() >= MAX_ATTEMPTS) {
                otpRepo.markUsed(token.getId());
            }
            return false;
        }

        otpRepo.markUsed(token.getId());
        return true;
    }

    private boolean isHashedOtp(String stored) {
        return stored != null && (stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$"));
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String generateNumericOtp(int digits) {
        int bound = (int) Math.pow(10, digits);
        int number = RANDOM.nextInt(bound);
        return String.format("%0" + digits + "d", number);
    }
}
