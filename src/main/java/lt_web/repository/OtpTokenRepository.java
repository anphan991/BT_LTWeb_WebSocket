package lt_web.repository;

import java.util.Optional;
import lt_web.entity.OtpToken;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository Spring Data JPA thao tác trực tiếp trên bảng {@code otp_tokens}.
 */
public interface OtpTokenRepository extends JpaRepository<OtpToken, Integer> {
    Optional<OtpToken> findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(String email, String otpType);

    void deleteByEmailAndOtpType(String email, String otpType);

    Optional<OtpToken> findTopByEmailAndOtpTypeOrderByCreatedAtDesc(String email, String otpType);
}
