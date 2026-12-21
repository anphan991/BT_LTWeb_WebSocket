package lt_web.controllers;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lt_web.entity.User;
import lt_web.models.JwtUserResponse;
import lt_web.security.CustomUserDetails;
import lt_web.services.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST Controller tra ve thong tin user da xac thuc qua Bearer JWT (/users/me, /users/). */
@RestController
@RequiredArgsConstructor
public class UserRestController {
    private final UserService userService;

    @GetMapping("/users/me")
    public ResponseEntity<JwtUserResponse> authenticatedUser(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new InsufficientAuthenticationException("Full authentication is required to access /users/me");
        }

        Object principal = authentication.getPrincipal();
        String ctx = request.getContextPath();
        if (principal instanceof CustomUserDetails cud) {
            if (cud.getId() != null) {
                User fresh = userService.get(cud.getId());
                if (fresh != null) {
                    return ResponseEntity.ok(JwtUserResponse.from(fresh, ctx));
                }
            }
            return ResponseEntity.ok(JwtUserResponse.builder()
                    .id(cud.getId() != null ? cud.getId() : 0)
                    .username(cud.getUsername())
                    .fullName(cud.getFullName())
                    .email(cud.getEmail())
                    .phone(cud.getPhone())
                    .images(cud.getImages())
                    .avatar(cud.getImages())
                    .roleid(cud.getRoleid())
                    .roleName(cud.getRoleName())
                    .authorities(List.of(cud.getRole()))
                    .enabled(cud.isEnabled())
                    .accountNonExpired(cud.isAccountNonExpired())
                    .credentialsNonExpired(cud.isCredentialsNonExpired())
                    .accountNonLocked(cud.isAccountNonLocked())
                    .build());
        }
        if (principal instanceof User user) {
            return ResponseEntity.ok(JwtUserResponse.from(user, ctx));
        }

        User fallback = userService.findByUsernameOrEmail(authentication.getName());
        if (fallback == null) {
            throw new InsufficientAuthenticationException("Authenticated user not found");
        }
        return ResponseEntity.ok(JwtUserResponse.from(fallback, ctx));
    }

    @GetMapping({"/users/", "/api/users"})
    public ResponseEntity<List<JwtUserResponse>> allUsers(HttpServletRequest request) {
        return fetchUsersResponse(request);
    }

    @GetMapping(value = "/users", headers = "Authorization")
    public ResponseEntity<List<JwtUserResponse>> allUsersWithBearer(HttpServletRequest request) {
        return fetchUsersResponse(request);
    }

    private ResponseEntity<List<JwtUserResponse>> fetchUsersResponse(HttpServletRequest request) {
        String ctx = request.getContextPath();
        List<JwtUserResponse> users = userService.getAll().stream()
                .map(u -> JwtUserResponse.from(u, ctx))
                .toList();
        return ResponseEntity.ok(users);
    }
}
