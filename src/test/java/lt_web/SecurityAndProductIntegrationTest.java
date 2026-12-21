package lt_web;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import lt_web.dto.ForgotPasswordDTO;
import lt_web.dto.ProductDTO;
import lt_web.dto.RegisterDTO;
import lt_web.dto.ResetPasswordDTO;
import lt_web.dto.UserDTO;
import lt_web.dto.VerifyOtpDTO;
import lt_web.entity.OtpToken;
import lt_web.entity.Product;
import lt_web.entity.User;
import lt_web.mapper.ProductMapper;
import lt_web.mapper.UserMapper;
import lt_web.repository.ProductJpaRepository;
import lt_web.repository.UserJpaRepository;
import lt_web.services.AuthService;
import lt_web.services.EmailService;
import lt_web.services.OtpService;
import lt_web.services.ProductService;
import lt_web.utils.CloudinaryService;
import lt_web.utils.Constant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndProductIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserJpaRepository userJpaRepository;

    @Autowired
    private ProductJpaRepository productJpaRepository;

    @Autowired
    private OtpService otpService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private ProductService productService;

    @Autowired
    private AuthService authService;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    @Test
    void customLoginWithUsernameOrEmailShowsHeaderInfoAndEnforcesRoleAccess() throws Exception {
        mockMvc.perform(get("/products"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        // dang nhap bang email cho user01
        MvcResult userLoginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "user01@gmail.com")
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"))
                .andReturn();

        MockHttpSession userSession = (MockHttpSession) userLoginResult.getRequest().getSession(false);
        assertNotNull(userSession);
        assertNotNull(userSession.getAttribute(Constant.SESSION_ACCOUNT));

        // header.html hien thi fullName, username, email, role va nut dang xuat
        mockMvc.perform(get("/home").session(userSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nguyễn Hữu Trung")))
                .andExpect(content().string(containsString("@user01")))
                .andExpect(content().string(containsString("user01@gmail.com")))
                .andExpect(content().string(containsString("USER")))
                .andExpect(content().string(containsString("Sản phẩm mới nhất")))
                .andExpect(content().string(containsString("Đăng xuất")));

        // user thuong truy cap dashboard/users bi chan 403
        mockMvc.perform(get("/dashboard").session(userSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/users").session(userSession))
                .andExpect(status().isForbidden());

        // logout bang spring security
        mockMvc.perform(post("/logout").with(csrf()).session(userSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?signedOut=1"));

        // dang nhap bang username cho admin
        MvcResult adminLoginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "admin")
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"))
                .andReturn();

        MockHttpSession adminSession = (MockHttpSession) adminLoginResult.getRequest().getSession(false);
        assertNotNull(adminSession);

        mockMvc.perform(get("/dashboard").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Thống kê người dùng và sản phẩm")))
                .andExpect(content().string(containsString("user01")));

        mockMvc.perform(get("/admin/user/list").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tổng sản phẩm")))
                .andExpect(content().string(containsString("user01")));
    }

    @Test
    void registerVerifyOtpAndForgotPasswordResetFlowWorksWithSpringSecurity() throws Exception {
        String email = "otp_test_" + System.nanoTime() + "@example.com";
        String username = "otpuser_" + System.nanoTime();

        when(emailService.sendActivationOtp(anyString(), anyString(), anyString())).thenReturn(true);
        when(emailService.sendForgotPasswordOtp(anyString(), anyString(), anyString())).thenReturn(true);

        // dang ky -> gui otp -> chua kich hoat khong the login
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("username", username)
                        .param("fullname", "Nguoi Dung OTP")
                        .param("email", email)
                        .param("phone", "0912345678")
                        .param("password", "secret123")
                        .param("repassword", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/verify-otp*"));

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", email)
                        .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?unactivated=true"));

        ArgumentCaptor<String> activationOtpCaptor = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(emailService)
                .sendActivationOtp(anyString(), anyString(), activationOtpCaptor.capture());

        OtpToken actToken = otpService.getLatestValidOtp(email, OtpToken.TYPE_ACTIVATION);
        assertNotNull(actToken);
        assertTrue(actToken.getOtpHash().startsWith("$2"));

        mockMvc.perform(post("/verify-otp")
                        .with(csrf())
                        .param("email", email)
                        .param("type", OtpToken.TYPE_ACTIVATION)
                        .param("otp", activationOtpCaptor.getValue()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?activated=1"));

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", email)
                        .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"));

        // quen mat khau -> gui otp -> doi mat khau -> login mat khau moi
        mockMvc.perform(post("/forgot-password")
                        .with(csrf())
                        .param("email", email))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/verify-otp*"));

        ArgumentCaptor<String> forgotOtpCaptor = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(emailService)
                .sendForgotPasswordOtp(anyString(), anyString(), forgotOtpCaptor.capture());

        OtpToken forgotToken = otpService.getLatestValidOtp(email, OtpToken.TYPE_FORGOT_PASSWORD);
        assertNotNull(forgotToken);
        assertTrue(forgotToken.getOtpHash().startsWith("$2"));

        MvcResult verifyForgot = mockMvc.perform(post("/verify-otp")
                        .with(csrf())
                        .param("email", email)
                        .param("type", "forgot")
                        .param("otp", forgotOtpCaptor.getValue()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/reset-password*"))
                .andReturn();

        MockHttpSession resetSession = (MockHttpSession) verifyForgot.getRequest().getSession(false);
        assertNotNull(resetSession);

        mockMvc.perform(post("/reset-password")
                        .with(csrf())
                        .session(resetSession)
                        .param("email", email)
                        .param("password", "newpass123")
                        .param("repassword", "newpass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?resetSuccess=1"));

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", username)
                        .param("password", "newpass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"));
    }

    @Test
    void mapstructDtoAndProductCrudSearchPaginationAndUserCountsWork() throws Exception {
        User user01 = userJpaRepository.findFirstByUserName("user01").orElseThrow();
        UserDTO mappedUserDto = userMapper.toDto(user01);
        assertEquals("user01", mappedUserDto.getUsername());
        assertEquals("USER", mappedUserDto.getRoleName());
        assertTrue(mappedUserDto.isEnabled());

        User mappedBackUser = userMapper.toEntity(mappedUserDto);
        assertEquals("user01", mappedBackUser.getUserName());

        long beforeUserCount = productService.countByUserId(user01.getId());

        when(cloudinaryService.saveImageWithCloudFallback(any(MultipartFile.class), anyString(), anyInt()))
                .thenReturn("https://res.cloudinary.com/demo/image/upload/sample-product.png");

        MvcResult loginRes = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "user01")
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginRes.getRequest().getSession(false);

        MockMultipartFile imageFile = new MockMultipartFile(
                "imageFile", "phone.png", "image/png", new byte[]{1, 2, 3, 4});

        mockMvc.perform(multipart("/products/add")
                        .file(imageFile)
                        .with(csrf())
                        .session(session)
                        .param("name", "Dien Thoai MapStruct Test")
                        .param("description", "San pham test upload Cloudinary va MapStruct")
                        .param("price", "12500000")
                        .param("quantity", "8")
                        .param("status", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products?saved=1"));

        long afterUserCount = productService.countByUserId(user01.getId());
        assertEquals(beforeUserCount + 1, afterUserCount);

        List<Product> createdList = productJpaRepository.findAll().stream()
                .filter(p -> "Dien Thoai MapStruct Test".equals(p.getName()))
                .toList();
        assertEquals(1, createdList.size());
        Product created = createdList.get(0);
        assertEquals("https://res.cloudinary.com/demo/image/upload/sample-product.png", created.getImages());

        ProductDTO dto = productMapper.toDto(created);
        assertEquals(user01.getId(), dto.getUserId());
        Product reverseEntity = productMapper.toEntity(dto);
        assertEquals("Dien Thoai MapStruct Test", reverseEntity.getName());

        mockMvc.perform(get("/products").session(session).param("keyword", "MapStruct Test").param("scope", "mine"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("myProductCount", afterUserCount))
                .andExpect(content().string(containsString("Dien Thoai MapStruct Test")));

        mockMvc.perform(multipart("/products/edit/" + created.getId())
                        .with(csrf())
                        .session(session)
                        .param("name", "Dien Thoai Cap Nhat")
                        .param("description", "Da cap nhat")
                        .param("price", "13000000")
                        .param("quantity", "12")
                        .param("status", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products?updated=1"));

        assertEquals("Dien Thoai Cap Nhat", productService.findById(created.getId()).getName());

        mockMvc.perform(post("/products/delete/" + created.getId())
                        .with(csrf())
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products?deleted=1"));

        assertEquals(beforeUserCount, productService.countByUserId(user01.getId()));
    }

    @Test
    void additionalPdfRoutesCountsAuthServiceAndCloudinaryDeleteWork() throws Exception {
        // trang chu "/" cung cap userCount va productCount
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("userCount", "productCount"));

        // route /resend-register-otp khong can dang nhap
        when(emailService.sendActivationOtp(anyString(), any(), anyString())).thenReturn(true);
        mockMvc.perform(post("/resend-register-otp")
                        .with(csrf())
                        .param("email", "user01@gmail.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/verify-otp*"));

        // AuthService register -> verifyRegister -> forgotPassword -> verifyResetOtp -> resetPassword
        String email = "authsvc_" + System.nanoTime() + "@example.com";
        String username = "authsvc_" + System.nanoTime();
        RegisterDTO regDto = RegisterDTO.builder()
                .username(username)
                .email(email)
                .fullName("Auth Service User")
                .password("pass123")
                .confirmPassword("pass123")
                .build();
        authService.register(regDto);

        ArgumentCaptor<String> regOtp = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(emailService, org.mockito.Mockito.atLeastOnce())
                .sendActivationOtp(org.mockito.ArgumentMatchers.eq(email), anyString(), regOtp.capture());
        assertTrue(authService.verifyRegister(email, regOtp.getValue()));

        authService.forgotPassword(email);
        ArgumentCaptor<String> resetOtp = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(emailService, org.mockito.Mockito.atLeastOnce())
                .sendForgotPasswordOtp(org.mockito.ArgumentMatchers.eq(email), anyString(), resetOtp.capture());
        assertTrue(authService.verifyResetOtp(email, resetOtp.getValue()));

        ResetPasswordDTO resetDto = ResetPasswordDTO.builder()
                .email(email)
                .password("newpass999")
                .confirmPassword("newpass999")
                .build();
        authService.resetPassword(resetDto.getEmail(), resetDto.getPassword());

        // Dang nhap Admin va kiem tra /users/create (mac dinh mat khau 123456), /users/edit/{id}, /users/delete/{id}
        MvcResult adminLogin = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", "admin")
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession adminSession = (MockHttpSession) adminLogin.getRequest().getSession(false);

        String createdUser = "created_" + System.nanoTime();
        mockMvc.perform(post("/users/create")
                        .with(csrf())
                        .session(adminSession)
                        .param("username", createdUser)
                        .param("fullName", "Created Default Pass")
                        .param("email", createdUser + "@example.com")
                        .param("roleName", "ROLE_USER")
                        .param("enabled", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users?userAdded=1"));

        User newlyCreated = userJpaRepository.findByUserName(createdUser).orElseThrow();
        assertTrue(newlyCreated.isEnabled());

        // Dang nhap bang user vua tao voi mat khau mac dinh 123456
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", createdUser)
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"));

        mockMvc.perform(get("/users/edit/" + newlyCreated.getId()).session(adminSession))
                .andExpect(status().isOk());

        mockMvc.perform(post("/users/delete/" + newlyCreated.getId())
                        .with(csrf())
                        .session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/admin/category/list?userDeleted=1*"));

        // Kiem tra /products/create va xoa anh Cloudinary khi update/delete
        when(cloudinaryService.saveImageWithCloudFallback(any(MultipartFile.class), anyString(), anyInt()))
                .thenReturn("https://res.cloudinary.com/demo/image/upload/v1/shopmvc/products/first.png")
                .thenReturn("https://res.cloudinary.com/demo/image/upload/v2/shopmvc/products/second.png");
        when(cloudinaryService.extractPublicIdFromUrl(anyString())).thenCallRealMethod();

        MockMultipartFile firstFile = new MockMultipartFile("image", "first.png", "image/png", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/products/create")
                        .file(firstFile)
                        .with(csrf())
                        .session(adminSession)
                        .param("name", "PDF Route Product")
                        .param("description", "Created via /products/create")
                        .param("price", "99000"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products?saved=1"));

        Product createdProd = productJpaRepository.findAll().stream()
                .filter(p -> "PDF Route Product".equals(p.getName()))
                .findFirst().orElseThrow();

        MockMultipartFile secondFile = new MockMultipartFile("image", "second.png", "image/png", new byte[]{4, 5, 6});
        mockMvc.perform(multipart("/products/edit/" + createdProd.getId())
                        .file(secondFile)
                        .with(csrf())
                        .session(adminSession)
                        .param("name", "PDF Route Product Updated")
                        .param("price", "150000"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products?updated=1"));

        org.mockito.Mockito.verify(cloudinaryService).delete("shopmvc/products/first");

        mockMvc.perform(post("/products/delete/" + createdProd.getId())
                        .with(csrf())
                        .session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/products?deleted=1"));

        org.mockito.Mockito.verify(cloudinaryService).delete("shopmvc/products/second");

        // verify ForgotPasswordDTO & VerifyOtpDTO instantiable
        ForgotPasswordDTO fpDto = new ForgotPasswordDTO(email);
        VerifyOtpDTO voDto = new VerifyOtpDTO(email, "123456");
        assertEquals(email, fpDto.getEmail());
        assertEquals("123456", voDto.getOtp());
    }
}
