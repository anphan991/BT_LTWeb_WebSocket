package lt_web.config;

import com.cloudinary.Cloudinary;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Khởi tạo bean Cloudinary từ biến môi trường hoặc tệp cấu hình ứng dụng.
 */
@Configuration
public class CloudinaryConfig {

    /**
     * Tạo bean {@link Cloudinary}; ưu tiên {@code cloudinary.url} nếu có, ngược lại dùng bộ 3 thông số kết nối.
     */
    @Bean
    public Cloudinary cloudinary(
            @Value("${cloudinary.url:}") String cloudinaryUrl,
            @Value("${cloudinary.cloud-name:${cloudinary.cloud_name:}}") String cloudName,
            @Value("${cloudinary.api-key:${cloudinary.api_key:}}") String apiKey,
            @Value("${cloudinary.api-secret:${cloudinary.api_secret:}}") String apiSecret) {
        if (cloudinaryUrl != null && !cloudinaryUrl.isBlank()) {
            return new Cloudinary(cloudinaryUrl.trim());
        }
        return new Cloudinary(Map.of(
                "cloud_name", cloudName == null ? "" : cloudName.trim(),
                "api_key", apiKey == null ? "" : apiKey.trim(),
                "api_secret", apiSecret == null ? "" : apiSecret.trim(),
                "secure", true
        ));
    }
}
