package lt_web.controllers;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lt_web.entity.User;
import lt_web.models.JwtInspectionResponse;
import lt_web.models.JwtUserResponse;
import lt_web.models.LoginResponse;
import lt_web.models.LoginUserModel;
import lt_web.models.RegisterUserModel;
import lt_web.security.CustomUserDetails;
import lt_web.services.AuthenticationService;
import lt_web.services.JwtService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST Controller cap phat va kiem tra Nimbus JOSE + JWT (/auth/signup, /auth/login, /auth/inspect). */
@RequestMapping("/auth")
@RestController
@RequiredArgsConstructor
public class AuthenticationController {
    private final JwtService jwtService;
    private final AuthenticationService authenticationService;

    @PostMapping("/signup")
    public ResponseEntity<JwtUserResponse> register(
            @RequestBody RegisterUserModel registerUser,
            HttpServletRequest request) {
        User registeredUser = authenticationService.signup(registerUser);
        return ResponseEntity.ok(JwtUserResponse.from(registeredUser, request.getContextPath()));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> authenticate(@RequestBody LoginUserModel loginUser) {
        User authenticatedUser = authenticationService.authenticate(loginUser);
        CustomUserDetails userDetails = CustomUserDetails.from(authenticatedUser);
        String jwtToken = jwtService.generateToken(userDetails);

        LoginResponse loginResponse = LoginResponse.builder()
                .token(jwtToken)
                .expiresIn(jwtService.getExpirationTime())
                .tokenType("Bearer")
                .username(authenticatedUser.getUserName())
                .email(authenticatedUser.getEmail())
                .fullName(authenticatedUser.getFullName())
                .role(authenticatedUser.getRoleName())
                .build();

        return ResponseEntity.ok(loginResponse);
    }

    @PostMapping("/inspect")
    public ResponseEntity<JwtInspectionResponse> inspectToken(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody(required = false) Map<String, String> body) {
        String token = null;
        if (body != null && body.get("token") != null && !body.get("token").isBlank()) {
            token = body.get("token");
        } else if (authHeader != null && authHeader.startsWith("Bearer ")) {
            token = authHeader.substring(7);
        }
        return ResponseEntity.ok(jwtService.inspectToken(token));
    }
}
