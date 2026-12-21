package lt_web.controllers.admin;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import lt_web.entity.User;
import lt_web.exceptions.DataAccessException;
import lt_web.services.UserService;
import lt_web.utils.AdminAccess;
import lt_web.utils.CloudinaryService;
import lt_web.utils.Constant;
import lt_web.utils.ValidationUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

@Controller
public class UserAddController {
    private static final Logger LOGGER = LoggerFactory.getLogger(UserAddController.class);

    private final UserService userService;
    private final CloudinaryService cloudinaryService;

    public UserAddController(UserService userService) {
        this(userService, null);
    }

    @Autowired
    public UserAddController(UserService userService, CloudinaryService cloudinaryService) {
        this.userService = userService;
        this.cloudinaryService = cloudinaryService;
    }

    @GetMapping({"/admin/user/add", "/users/add", "/users/create"})
    public String showAddUser(
            @RequestParam(value = "returnTo", required = false) String returnTo,
            HttpServletRequest req,
            Model model) {
        if (!AdminAccess.isAdmin(req)) {
            return "redirect:/admin/category/list?forbidden=1#users-section";
        }
        User user = new User();
        user.setRoleid(5);
        user.setStatus(1);
        return showForm(model, user, null, null, returnTo);
    }

    @PostMapping({"/admin/user/add", "/users/add", "/users/create"})
    public String handleAddUser(
            @RequestParam(value = "username", required = false) String rawUsername,
            @RequestParam(value = "fullname", required = false) String rawFullname,
            @RequestParam(value = "fullName", required = false) String rawFullNameCamel,
            @RequestParam(value = "email", required = false) String rawEmail,
            @RequestParam(value = "phone", required = false) String rawPhone,
            @RequestParam(value = "roleid", required = false) String rawRoleId,
            @RequestParam(value = "roleName", required = false) String rawRoleName,
            @RequestParam(value = "status", required = false) String rawStatus,
            @RequestParam(value = "enabled", required = false) Boolean enabledParam,
            @RequestParam(value = "password", required = false) String password,
            @RequestParam(value = "images", required = false) MultipartFile imagesFile,
            @RequestParam(value = "returnTo", required = false) String returnTo,
            HttpServletRequest req,
            Model model) {
        if (!AdminAccess.isAdmin(req)) {
            return "redirect:/admin/category/list?forbidden=1#users-section";
        }

        String username = trim(rawUsername);
        String fullname = trim(rawFullname != null && !rawFullname.isBlank() ? rawFullname : rawFullNameCamel);
        User user = new User();
        user.setUserName(username);
        user.setFullName(fullname);
        user.setEmail(trimOrNull(rawEmail));
        user.setPhone(trimOrNull(rawPhone));
        user.setRoleid(parseRole(rawRoleId, rawRoleName));
        user.setStatus(parseStatus(rawStatus, enabledParam));

        Map<String, String> errors = new LinkedHashMap<>();
        if (username.isBlank()) {
            errors.put("username", "Tên đăng nhập không được để trống.");
        } else if (!ValidationUtil.isValidUsername(username)) {
            errors.put("username", "Tên đăng nhập từ 3-50 ký tự, chỉ gồm chữ, số, '.', '_' hoặc '-'.");
        }
        if (fullname.isEmpty()) {
            errors.put("fullname", "Họ và tên không được để trống.");
        } else if (fullname.length() < 2 || fullname.length() > 100) {
            errors.put("fullname", "Họ và tên phải từ 2 đến 100 ký tự.");
        }
        if (user.getEmail() != null && !ValidationUtil.isValidEmail(user.getEmail())) {
            errors.put("email", "Địa chỉ email không đúng định dạng.");
        }
        if (user.getPhone() != null && !ValidationUtil.isValidPhone(user.getPhone())) {
            errors.put("phone", "Số điện thoại phải gồm 9-15 chữ số hợp lệ.");
        }
        String effectivePassword = (password == null || password.isBlank()) ? "123456" : password;
        if (password != null && !password.isBlank() && !ValidationUtil.isValidPassword(password)) {
            errors.put("password", "Mật khẩu phải từ 6 đến 100 ký tự.");
        }

        if (!errors.containsKey("username") && userService.checkExistUsername(username)) {
            errors.put("username", "Tên đăng nhập đã tồn tại.");
        }
        if (!errors.containsKey("email") && user.getEmail() != null && userService.checkExistEmail(user.getEmail())) {
            errors.put("email", "Email đã tồn tại.");
        }
        if (!errors.containsKey("phone") && user.getPhone() != null && userService.checkExistPhone(user.getPhone())) {
            errors.put("phone", "Số điện thoại đã tồn tại.");
        }

        if (imagesFile != null && !imagesFile.isEmpty()) {
            if (imagesFile.getSize() > 5L * 1024 * 1024) {
                errors.put("images", "Kích thước ảnh đại diện tối đa 5MB.");
            } else if (cloudinaryService != null) {
                try {
                    String storedAvatar = cloudinaryService.saveImageWithCloudFallback(imagesFile, "shopmvc/avatars", 500);
                    user.setAvatar(storedAvatar);
                } catch (Exception e) {
                    LOGGER.warn("Không thể upload ảnh đại diện user", e);
                    errors.put("images", "Không thể lưu ảnh đại diện. Vui lòng thử file JPG, PNG, GIF hoặc WEBP hợp lệ.");
                }
            }
        }

        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return showForm(model, user, fullname, errors.values().iterator().next(), returnTo);
        }

        try {
            userService.create(user, effectivePassword);
            if ("users".equalsIgnoreCase(returnTo)) {
                return "redirect:/admin/user/list?userAdded=1";
            }
            if (req.getRequestURI() != null && req.getRequestURI().endsWith("/users/create")) {
                return "redirect:/users?userAdded=1";
            }
            return "redirect:/admin/category/list?userAdded=1#users-section";
        } catch (DataAccessException e) {
            LOGGER.warn("Không thể thêm tài khoản", e);
            return showForm(model, user, fullname, "Không thể lưu tài khoản. Vui lòng thử lại.", returnTo);
        }
    }

    private String showForm(Model model, User user, String draftFullname, String alert, String returnTo) {
        model.addAttribute("user", user);
        model.addAttribute("formMode", "add");
        if (draftFullname != null) {
            model.addAttribute("draftFullname", draftFullname);
        }
        if (returnTo != null && !returnTo.isBlank()) {
            model.addAttribute("returnTo", returnTo.trim());
        }
        if (alert != null) {
            model.addAttribute("alert", alert);
        }
        return Constant.View.ADMIN_USER_FORM;
    }

    private int parseRole(String value, String roleName) {
        if (roleName != null && !roleName.isBlank()) {
            String clean = roleName.trim().toUpperCase().replaceFirst("^ROLE_", "");
            if ("ADMIN".equals(clean)) {
                return 1;
            }
            if ("MANAGER".equals(clean)) {
                return 2;
            }
            if ("CSKH".equals(clean)) {
                return 4;
            }
            return 5;
        }
        if (value == null || value.isBlank()) {
            return 5;
        }
        try {
            int role = Integer.parseInt(value.trim());
            return role == 1 || role == 2 || role == 4 || role == 5 ? role : 5;
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    private int parseStatus(String value, Boolean enabledParam) {
        if (value != null && !value.isBlank()) {
            return "0".equals(trim(value)) ? 0 : 1;
        }
        if (enabledParam != null) {
            return enabledParam ? 1 : 0;
        }
        return 1;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimOrNull(String value) {
        String trimmed = trim(value);
        return trimmed.isBlank() ? null : trimmed;
    }
}
