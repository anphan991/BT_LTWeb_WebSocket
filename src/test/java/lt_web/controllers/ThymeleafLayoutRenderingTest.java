package lt_web.controllers;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.time.LocalDateTime;
import java.util.List;
import lt_web.config.GlobalTemplateAdvice;
import lt_web.controllers.admin.CategoryAddController;
import lt_web.controllers.admin.CategoryDeleteController;
import lt_web.controllers.admin.CategoryEditController;
import lt_web.controllers.admin.CategoryListController;
import lt_web.controllers.admin.UserAddController;
import lt_web.controllers.admin.UserDeleteController;
import lt_web.controllers.admin.UserEditController;
import lt_web.controllers.admin.UserListController;
import lt_web.entity.Category;
import lt_web.entity.OtpToken;
import lt_web.entity.User;
import lt_web.entity.Video;
import lt_web.services.CategoryService;
import lt_web.services.OtpService;
import lt_web.services.RememberMeService;
import lt_web.services.UserService;
import lt_web.services.VideoService;
import lt_web.utils.CloudinaryService;
import lt_web.utils.Constant;
import nz.net.ultraq.thymeleaf.layoutdialect.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class ThymeleafLayoutRenderingTest {
    private MockMvc mockMvc;
    private User admin;
    private User member;
    private Category sampleCategory;
    private Video sampleVideo;

    @BeforeEach
    void setUp() {
        admin = new User("24162004@student.hcmute.edu.vn", "admin", "Phan Khánh An",
                "hashed", GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR, 1, "0901234567",
                new Date(System.currentTimeMillis()));
        admin.setId(1);
        admin.setStatus(1);

        member = new User("test1@shop.local", "test1", "Nguyen Van A",
                "hashed", null, 3, "0909999999", new Date(System.currentTimeMillis()));
        member.setId(2);
        member.setStatus(1);

        sampleCategory = new Category(1, "Laptop Gaming", "default-men.svg");
        sampleVideo = new Video(10, "MySQL Basics", "default-video-poster.svg",
                "https://www.youtube.com/watch?v=zsjvFFKOm3c", "Video demo", 120, 1,
                LocalDateTime.now(), admin);

        CategoryService cateService = new StubCategoryService(sampleCategory);
        UserService userService = new StubUserService(admin, member);
        VideoService videoService = new StubVideoService(sampleVideo);
        OtpService otpService = new StubOtpService();
        RememberMeService rememberMeService = new RememberMeService(null);
        CloudinaryService cloudinaryService = new CloudinaryService("", "", "", "", "test");

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        engine.addDialect(new LayoutDialect());
        engine.addDialect(new SpringSecurityDialect());

        ThymeleafViewResolver viewResolver = new ThymeleafViewResolver();
        viewResolver.setTemplateEngine(engine);
        viewResolver.setCharacterEncoding("UTF-8");

        mockMvc = MockMvcBuilders.standaloneSetup(
                        new HomeServlet(cateService, videoService, userService),
                        new LoginServlet(userService, rememberMeService),
                        new RegisterController(userService, otpService),
                        new ForgotPasswordController(userService, otpService),
                        new VerifyOtpController(otpService, userService),
                        new ResetPasswordController(userService, otpService),
                        new ProfileController(userService, otpService, cloudinaryService),
                        new AuthViewController(),
                        new VideoController(videoService, userService, cloudinaryService),
                        new ErrorServlet(),
                        new CategoryListController(cateService, userService),
                        new CategoryAddController(cateService, cloudinaryService),
                        new CategoryEditController(cateService, cloudinaryService),
                        new CategoryDeleteController(cateService),
                        new UserListController(userService),
                        new UserAddController(userService),
                        new UserEditController(userService),
                        new UserDeleteController(userService))
                .setControllerAdvice(new GlobalTemplateAdvice(userService))
                .setViewResolvers(viewResolver)
                .build();
    }

    @Test
    void publicAndAuthViewsRenderThymeleafLayoutWithHeaderImageAndStudentFooter() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("app-brand-mark")))
                .andExpect(content().string(containsString("bi-layers-fill")))
                .andExpect(content().string(not(containsString("app-brand-avatar"))))
                .andExpect(content().string(not(containsString(GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR))))
                .andExpect(content().string(containsString("Phan Khánh An")))
                .andExpect(content().string(containsString("24162004")))
                .andExpect(content().string(containsString("Thymeleaf Layout Dialect")));

        mockMvc.perform(get("/login").param("registered", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tạo tài khoản thành công")))
                .andExpect(content().string(containsString("24162004")));

        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tạo tài khoản")));

        mockMvc.perform(get("/forgot-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quên mật khẩu")));

        mockMvc.perform(get("/verify-otp").param("email", "test@shop.local").param("type", "activation"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("test@shop.local")));

        mockMvc.perform(get("/reset-password").param("email", "test@shop.local"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đặt lại mật khẩu")));

        mockMvc.perform(get("/error"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Về trang chủ")));
    }

    @Test
    void memberAndVideoAndAdminViewsRenderWithThymeleafLayoutDialect() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(Constant.SESSION_ACCOUNT, admin);
        session.setAttribute(Constant.SESSION_USERNAME, admin.getUserName());
        session.setAttribute("csrfToken", "test-csrf-token");

        mockMvc.perform(get("/").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Video nổi bật gần đây")))
                .andExpect(content().string(containsString("Laptop Gaming")))
                .andExpect(content().string(containsString("app-brand-mark")))
                .andExpect(content().string(not(containsString("app-brand-avatar"))))
                .andExpect(content().string(containsString(GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR)));

        mockMvc.perform(get("/home").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Laptop Gaming")));

        mockMvc.perform(get("/profile").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hồ sơ cá nhân")));

        mockMvc.perform(get("/video").session(session).param("saved", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã thêm video mới thành công")))
                .andExpect(content().string(containsString("MySQL Basics")));

        mockMvc.perform(get("/video/detail").session(session).param("id", "10"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("MySQL Basics")));

        mockMvc.perform(get("/video/add").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Thêm Video mới")));

        mockMvc.perform(get("/video/edit").session(session).param("id", "10"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Cập nhật Video")));

        mockMvc.perform(get("/admin/category/list").session(session).param("categoryUpdated", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ShopSpringBoot Admin")))
                .andExpect(content().string(containsString("Laptop Gaming")))
                .andExpect(content().string(containsString("Đã cập nhật danh mục thành công")))
                .andExpect(content().string(containsString("24162004")));

        mockMvc.perform(get("/admin/category/add").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Thêm danh mục")));

        mockMvc.perform(get("/admin/category/edit").session(session).param("id", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chỉnh sửa danh mục")));

        mockMvc.perform(get("/admin/category/delete").session(session).param("id", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Xác nhận xóa")));

        mockMvc.perform(get("/admin/user/list").session(session).param("userAdded", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quản lý Tài khoản")))
                .andExpect(content().string(containsString("Đã thêm tài khoản mới thành công")));

        mockMvc.perform(get("/admin/user/add").session(session).param("returnTo", "users"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Thêm tài khoản")));

        mockMvc.perform(get("/admin/user/edit").session(session).param("id", "1").param("returnTo", "users"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chỉnh sửa tài khoản")));

        mockMvc.perform(get("/admin/user/delete").session(session).param("id", "2").param("returnTo", "users"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Xóa tài khoản")))
                .andExpect(content().string(containsString("test1")));

        mockMvc.perform(get("/login").param("error", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Username/email hoặc mật khẩu không đúng")));

        mockMvc.perform(get("/access-denied"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("403")));

        mockMvc.perform(get("/user/profile"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nimbus JOSE + JWT")))
                .andExpect(content().string(containsString("24162004")));
    }

    @Test
    void headerBrandAlwaysShowsIconWhileUserAvatarShowsOnRight() throws Exception {
        // Before login: header brand keeps ShopSpringBoot icon without Admin avatar
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("app-brand-mark")))
                .andExpect(content().string(containsString("bi-layers-fill")))
                .andExpect(content().string(not(containsString("app-brand-avatar"))))
                .andExpect(content().string(not(containsString(GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR))));

        // Non-admin user without avatar: never inherits Admin avatar, keeps ShopSpringBoot icon
        MockHttpSession memberSession = new MockHttpSession();
        memberSession.setAttribute(Constant.SESSION_ACCOUNT, member);
        memberSession.setAttribute(Constant.SESSION_USERNAME, member.getUserName());
        memberSession.setAttribute("csrfToken", "member-csrf");

        String updatedCategoryUrl = "https://res.cloudinary.com/demo/image/upload/cat-updated.jpg";
        sampleCategory.setIcon(updatedCategoryUrl);

        for (String route : new String[]{"/", "/home", "/profile"}) {
            mockMvc.perform(get(route).session(memberSession))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("app-brand-mark")))
                    .andExpect(content().string(containsString("bi-layers-fill")))
                    .andExpect(content().string(not(containsString("app-brand-avatar"))))
                    .andExpect(content().string(not(containsString(GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR))));
        }

        // User sees updated Category image from Admin on both / and /home
        mockMvc.perform(get("/").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(updatedCategoryUrl)));
        mockMvc.perform(get("/home").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(updatedCategoryUrl)));

        // Non-admin user with own Cloudinary avatar: shows own avatar on right pill only
        String memberCloudinaryUrl = "https://res.cloudinary.com/demo/image/upload/member-own.jpg";
        member.setAvatar(memberCloudinaryUrl);
        for (String route : new String[]{"/", "/home", "/profile"}) {
            mockMvc.perform(get(route).session(memberSession))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("app-brand-mark")))
                    .andExpect(content().string(containsString(memberCloudinaryUrl)))
                    .andExpect(content().string(not(containsString(GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR))));
        }

        // Admin logged in: keeps brand icon on left and shows Admin avatar only on right pill
        MockHttpSession adminSession = new MockHttpSession();
        adminSession.setAttribute(Constant.SESSION_ACCOUNT, admin);
        adminSession.setAttribute(Constant.SESSION_USERNAME, admin.getUserName());
        String updatedAdminCloudinaryUrl = "https://res.cloudinary.com/demo/image/upload/admin-updated.jpg";
        admin.setAvatar(updatedAdminCloudinaryUrl);
        mockMvc.perform(get("/").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("app-brand-mark")))
                .andExpect(content().string(not(containsString("app-brand-avatar"))))
                .andExpect(content().string(containsString(updatedAdminCloudinaryUrl)));
    }

    private static final class StubCategoryService implements CategoryService {
        private final Category item;
        private StubCategoryService(Category item) { this.item = item; }
        @Override public void insert(Category category) {}
        @Override public void edit(Category category) {}
        @Override public void delete(int id) {}
        @Override public Category get(int id) { return id == item.getCateid() ? item : null; }
        @Override public Category get(String name) { return item; }
        @Override public List<Category> getAll() { return List.of(item); }
        @Override public List<Category> search(String keyword) { return List.of(item); }
        @Override public List<Category> findAll() { return List.of(item); }
        @Override public Category findById(int id) { return get(id); }
        @Override public void create(Category category) {}
        @Override public void update(Category category) {}
        @Override public List<Category> findByCategoryname(String catname) { return List.of(item); }
        @Override public List<Category> findByCategoryname(String catname, int page, int pagesize) { return List.of(item); }
        @Override public List<Category> findAll(int page, int pagesize) { return List.of(item); }
        @Override public int count() { return 1; }
        @Override public int countByCategoryname(String catname) { return 1; }
    }

    private static final class StubUserService implements UserService {
        private final User admin;
        private final User member;
        private StubUserService(User admin, User member) {
            this.admin = admin;
            this.member = member;
        }
        @Override public User login(String username, String password) { return null; }
        @Override public User get(String username) { return "admin".equals(username) ? admin : (member.getUserName().equals(username) ? member : null); }
        @Override public User get(int id) { return id == admin.getId() ? admin : (id == member.getId() ? member : null); }
        @Override public User findByEmail(String email) { return admin; }
        @Override public boolean register(String u, String p, String e, String f, String ph) { return true; }
        @Override public boolean activateUser(String email) { return true; }
        @Override public boolean resetPassword(String email, String rawPassword) { return true; }
        @Override public boolean create(User user, String rawPassword) { return true; }
        @Override public boolean update(User user, String rawPassword) { return true; }
        @Override public User updateProfile(int userId, String fullName, String phone, String avatar) { return admin; }
        @Override public User updateEmail(int userId, String newEmail) { return admin; }
        @Override public void delete(int id) {}
        @Override public int migrateLegacyPasswords() { return 0; }
        @Override public boolean checkExistEmail(String email) { return false; }
        @Override public boolean checkExistEmail(String email, int excludedId) { return false; }
        @Override public boolean checkExistUsername(String username) { return false; }
        @Override public boolean checkExistUsername(String username, int excludedId) { return false; }
        @Override public boolean checkExistPhone(String phone) { return false; }
        @Override public boolean checkExistPhone(String phone, int excludedId) { return false; }
        @Override public List<User> getAll() { return List.of(admin); }
        @Override public List<User> findAll(int page, int pageSize) { return List.of(admin); }
        @Override public List<User> search(String keyword, Integer roleid, int page, int pageSize) { return List.of(admin); }
        @Override public int count() { return 1; }
        @Override public int countSearch(String keyword, Integer roleid) { return 1; }
        @Override public int countByRole(int roleid) { return roleid == 1 ? 1 : 0; }
        @Override public int countByStatus(int status) { return status == 1 ? 1 : 0; }
    }

    private static final class StubVideoService implements VideoService {
        private final Video video;
        private StubVideoService(Video video) { this.video = video; }
        @Override public List<Video> findAll() { return List.of(video); }
        @Override public List<Video> findAll(int page, int pagesize) { return List.of(video); }
        @Override public List<Video> findLatest(int limit) { return List.of(video); }
        @Override public List<Video> findByUserId(int userId) { return List.of(video); }
        @Override public List<Video> findByUserId(int userId, int page, int pagesize) { return List.of(video); }
        @Override public int count() { return 1; }
        @Override public int countByUserId(int userId) { return 1; }
        @Override public List<Video> search(String keyword, Integer userId, int page, int pagesize) { return List.of(video); }
        @Override public int countSearch(String keyword, Integer userId) { return 1; }
        @Override public Video findById(int id) { return id == video.getVideoId() ? video : null; }
        @Override public void create(Video v) {}
        @Override public void update(Video v) {}
        @Override public void delete(int id) {}
        @Override public void incrementViews(int id) {}
    }

    private static final class StubOtpService implements OtpService {
        @Override public String generateAndSendActivationOtp(String email, String fullName) { return "123456"; }
        @Override public String generateAndSendForgotPasswordOtp(String email, String fullName) { return "123456"; }
        @Override public String generateAndSendEmailChangeOtp(String newEmail, String fullName) { return "123456"; }
        @Override public boolean resendOtp(String email, String otpType, String fullName) { return true; }
        @Override public OtpToken getLatestValidOtp(String email, String otpType) { return null; }
        @Override public boolean verifyActivationOtp(String email, String otpCode) { return true; }
        @Override public boolean verifyForgotPasswordOtp(String email, String otpCode) { return true; }
        @Override public boolean verifyEmailChangeOtp(String email, String otpCode) { return true; }
    }
}
