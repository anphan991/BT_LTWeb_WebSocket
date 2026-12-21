package lt_web.security;

import java.util.Collection;
import java.util.List;
import lombok.Getter;
import lt_web.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

@Getter
public class CustomUserDetails implements UserDetails {
    private static final long serialVersionUID = 1L;

    private final Integer id;
    private final String username;
    private final String email;
    private final String password;
    private final String fullName;
    private final String images;
    private final String role;
    private final String roleName;
    private final int roleid;
    private final boolean enabled;
    private final String phone;

    public CustomUserDetails(
            Integer id,
            String username,
            String email,
            String password,
            String fullName,
            String images,
            String roleName,
            int roleid,
            boolean enabled,
            String phone) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.password = password;
        this.fullName = (fullName != null && !fullName.isBlank()) ? fullName : username;
        this.images = images;
        String cleanRole = normalizeRoleName(roleName, roleid);
        this.roleName = cleanRole;
        this.role = "ROLE_" + cleanRole;
        this.roleid = roleid;
        this.enabled = enabled;
        this.phone = phone;
    }

    public static CustomUserDetails from(User user) {
        return new CustomUserDetails(
                user.getId(),
                user.getUserName(),
                user.getEmail(),
                user.getPassWord(),
                user.getFullName(),
                user.getImages(),
                user.getRoleName(),
                user.getRoleid(),
                user.isEnabled(),
                user.getPhone()
        );
    }

    private static String normalizeRoleName(String rawRoleName, int roleid) {
        if (rawRoleName != null && !rawRoleName.isBlank()) {
            return rawRoleName.trim().toUpperCase().replaceFirst("^ROLE_", "");
        }
        if (roleid == 1) {
            return "ADMIN";
        }
        if (roleid == 2) {
            return "MANAGER";
        }
        if (roleid == 4) {
            return "CSKH";
        }
        return "USER";
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
