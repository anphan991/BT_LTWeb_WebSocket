package lt_web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.SignedJWT;
import java.util.Map;
import lt_web.entity.User;
import lt_web.repository.UserJpaRepository;
import lt_web.security.CustomUserDetails;
import lt_web.services.EmailService;
import lt_web.services.JwtService;
import lt_web.utils.CloudinaryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JwtAuthenticationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserJpaRepository userJpaRepository;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    @Test
    void signupLoginAndProtectedUserEndpointsWorkWithNimbusJwt() throws Exception {
        String uniqueEmail = "jwt_" + System.nanoTime() + "@hcmute.edu.vn";
        String signupPayload = objectMapper.writeValueAsString(Map.of(
                "email", uniqueEmail,
                "password", "123456",
                "fullName", "Nguyễn Hữu Trung JWT"
        ));

        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(uniqueEmail))
                .andExpect(jsonPath("$.fullName").value("Nguyễn Hữu Trung JWT"))
                .andExpect(jsonPath("$.roleName").value("USER"))
                .andExpect(jsonPath("$.enabled").value(true));

        // Duplicate email returns 400 ProblemDetail
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Login with email -> Nimbus JWT returned
        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", uniqueEmail,
                "password", "123456"
        ));

        MvcResult loginRes = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").value(3600000))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String token = loginJson.get("token").asString();
        assertNotNull(SignedJWT.parse(token));

        // Inspect endpoint verifies Nimbus signature and claims
        mockMvc.perform(post("/auth/inspect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", token))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.signatureValid").value(true))
                .andExpect(jsonPath("$.algorithm").value("HS256"));

        // Access /users/me without token -> 401 ProblemDetail
        mockMvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Access /users/ without token -> 401 ProblemDetail
        mockMvc.perform(get("/users/"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Access /users/me with valid Nimbus Bearer JWT -> 200 OK
        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(uniqueEmail))
                .andExpect(jsonPath("$.fullName").value("Nguyễn Hữu Trung JWT"))
                .andExpect(jsonPath("$.images").isNotEmpty());

        // Access /users/ with valid Nimbus Bearer JWT -> 200 OK list
        mockMvc.perform(get("/users/")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))));

        // Access /users (no trailing slash) with Bearer header -> 200 OK JSON
        mockMvc.perform(get("/users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))));

        // Regular USER Bearer JWT cannot access ADMIN /dashboard -> 403 ProblemDetail
        mockMvc.perform(get("/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.description").value("You are not authorized to access this resource"));
    }

    @Test
    void exceptionHandlerReturnsStructuredProblemDetailsForAuthAndJwtErrors() throws Exception {
        // Bad credentials -> 401
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "user01@gmail.com",
                                "password", "wrongpass"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.description").value("The username or password is incorrect"));

        // Disabled / locked user -> 403
        User lockedUser = new User();
        String lockedUsername = "locked_" + System.nanoTime();
        lockedUser.setUserName(lockedUsername);
        lockedUser.setEmail(lockedUsername + "@example.com");
        lockedUser.setFullName("Locked User");
        lockedUser.setStatus(0);
        // Save via signup then disable
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", lockedUser.getEmail(),
                                "username", lockedUsername,
                                "password", "123456",
                                "fullName", "Locked User"))))
                .andExpect(status().isOk());
        User persistedLocked = userJpaRepository.findByUserName(lockedUsername).orElseThrow();
        persistedLocked.setStatus(0);
        userJpaRepository.save(persistedLocked);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", lockedUser.getEmail(),
                                "password", "123456"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.description").value("The account is locked"));

        // Malformed JWT -> 401
        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer dfdfdfdfd"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.description").value("The JWT token is invalid"));

        // Invalid signature JWT -> 401
        User user01 = userJpaRepository.findFirstByUserName("user01").orElseThrow();
        String validToken = jwtService.generateToken(CustomUserDetails.from(user01));
        String[] segments = validToken.split("\\.");
        String tamperedToken = segments[0] + "." + segments[1] + ".invalidSignatureSegment";

        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.description").value("The JWT signature is invalid"));

        // Expired JWT -> 401
        JwtService expiredJwtService = new JwtService(
                "3cfa76ef14937c1c0ea519f8fc057a80fcd04a7420f8e8bcd0a7567c272e007b",
                -5000L,
                "ShopSpringBoot");
        String expiredToken = expiredJwtService.generateToken(CustomUserDetails.from(user01));

        mockMvc.perform(get("/users/me")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.description").value("The JWT token has expired"));
    }

    @Test
    void jwtProfileAndLoginUiRenderWithBtSpringSecurity7Theme() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"Login\"")))
                .andExpect(content().string(containsString("/js/mainjs.js")))
                .andExpect(content().string(containsString("ShopSpringBoot")));

        mockMvc.perform(get("/user/profile"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jwtProfileRoot")))
                .andExpect(content().string(containsString("Nimbus JOSE + JWT")))
                .andExpect(content().string(containsString("id=\"profile\"")))
                .andExpect(content().string(containsString("id=\"images\"")))
                .andExpect(content().string(containsString("id=\"logout\"")))
                .andExpect(content().string(containsString("/js/mainjs.js")))
                .andExpect(content().string(containsString("24162004")));
    }

    @Test
    void loginNeverRedirectLoopsAndMultiTabLogoutWorksWithoutCrashing() throws Exception {
        User admin = userJpaRepository.findFirstByUserName("admin").orElseThrow();

        // 1. Stale session attribute without Spring Security context must render /login (never bounce to /waiting)
        MockHttpSession staleSession = new MockHttpSession();
        staleSession.setAttribute("account", admin);
        staleSession.setAttribute("username", admin.getUserName());

        mockMvc.perform(get("/login").session(staleSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("loginForm")));

        // 2. /waiting without SecurityContext redirects once to /login, which renders 200 OK
        mockMvc.perform(get("/waiting").session(staleSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        // 3. POST /logout even from a stale tab without CSRF token cleanly redirects to /login?signedOut=1
        mockMvc.perform(post("/logout").session(staleSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?signedOut=1"));

        mockMvc.perform(get("/login").param("signedOut", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã đăng xuất thành công")));

        // 4. GET /logout also redirects safely instead of 404/error
        mockMvc.perform(get("/logout"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?signedOut=1"));

        // 5. Two concurrent web logins for same user stay valid across tabs (no maximumSessions crash)
        MvcResult tab1Login = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "admin")
                        .param("password", "123456")
                        .param("remember", "on"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"))
                .andReturn();
        MockHttpSession tab1Session = (MockHttpSession) tab1Login.getRequest().getSession(false);
        assertNotNull(tab1Session);

        MvcResult tab2Login = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "admin")
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"))
                .andReturn();
        MockHttpSession tab2Session = (MockHttpSession) tab2Login.getRequest().getSession(false);
        assertNotNull(tab2Session);

        // Both Tab 1 and Tab 2 remain usable
        mockMvc.perform(get("/dashboard").session(tab1Session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/dashboard").session(tab2Session))
                .andExpect(status().isOk());

        // Visiting /login with active Tab 1 session + remember cookie redirects to /waiting -> /dashboard (no loop)
        mockMvc.perform(get("/login").session(tab1Session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"));
        mockMvc.perform(get("/waiting").session(tab1Session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        // Visiting /login?signedOut=1 even if remember cookie is present never bounces back to /waiting
        jakarta.servlet.http.Cookie rememberCookie = tab1Login.getResponse().getCookie("remember_token");
        assertNotNull(rememberCookie);
        mockMvc.perform(get("/login").param("signedOut", "1").cookie(rememberCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã đăng xuất thành công")));
    }
}
