package lt_web.models;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lt_web.entity.User;

/** Safe JSON projection of a User for JWT REST endpoints without lazy relations or password hash. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JwtUserResponse {
    private int id;
    private String username;
    private String fullName;
    private String email;
    private String phone;
    private String images;
    private String avatar;
    private int roleid;
    private String roleName;
    private List<String> authorities;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private boolean enabled;
    private boolean accountNonExpired;
    private boolean credentialsNonExpired;
    private boolean accountNonLocked;

    public static JwtUserResponse from(User user, String contextPath) {
        if (user == null) {
            return null;
        }
        String rawAvatar = user.getImages();
        String resolvedImages = resolveImageUrl(contextPath, rawAvatar);
        String cleanRole = user.getRoleName();
        return JwtUserResponse.builder()
                .id(user.getId())
                .username(user.getUserName())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .images(resolvedImages)
                .avatar(rawAvatar)
                .roleid(user.getRoleid())
                .roleName(cleanRole)
                .authorities(List.of("ROLE_" + cleanRole))
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .enabled(user.isEnabled())
                .accountNonExpired(true)
                .credentialsNonExpired(true)
                .accountNonLocked(user.isEnabled())
                .build();
    }

    private static String resolveImageUrl(String contextPath, String rawAvatar) {
        if (rawAvatar == null || rawAvatar.isBlank()) {
            return null;
        }
        String trimmed = rawAvatar.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String prefix = contextPath == null ? "" : contextPath;
        return prefix + "/image?fname=" + URLEncoder.encode(trimmed, StandardCharsets.UTF_8);
    }
}
