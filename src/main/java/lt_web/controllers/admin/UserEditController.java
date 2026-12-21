package lt_web.controllers.admin;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import lt_web.entity.User;
import lt_web.exceptions.DataAccessException;
import lt_web.security.SecurityUtils;
import lt_web.services.UserService;
import lt_web.utils.AdminAccess;
import lt_web.utils.CloudinaryService;
import lt_web.utils.Constant;
import lt_web.utils.FileStorage;
import lt_web.utils.ValidationUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

@Controller
public class UserEditController {
    private static final Logger LOGGER = LoggerFactory.getLogger(UserEditController.class);

    private final UserService userService;
    private final CloudinaryService cloudinaryService;

    public UserEditController(UserService userService) {
        this(userService, null);
    }

    @Autowired
    public UserEditController(UserService userService, CloudinaryService cloudinaryService) {
        this.userService = userService;
        this.cloudinaryService = cloudinaryService;
    }

    @GetMapping({"/admin/user/edit", "/users/edit", "/users/edit/{id}"})
    public String showEditUser(
            @PathVariable(value = "id", required = false) String pathId,
            @RequestParam(value = "id", required = false) String idParam,
            @RequestParam(value = "returnTo", required = false) String returnTo,
            HttpServletRequest req,
            Model model) {
        if (!AdminAccess.isAdmin(req)) {
            return "redirect:/admin/category/list?forbidden=1#users-section";
        }
        User user = userService.get(parseId(pathId != null ? pathId : idParam));
        if (user == null) {
            return redirectWithParam(returnTo, "userError=missing");
        }
        return showForm(model, user, null, null, returnTo);
    }

    @PostMapping({"/admin/user/edit", "/users/edit", "/users/edit/{id}"})
    public String handleEditUser(
            @PathVariable(value = "id", required = false) String pathId,
            @RequestParam(value = "id", required = false) String idParam,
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

        int id = parseId(pathId != null ? pathId : idParam);
        User existing = userService.get(id);
        if (existing == null) {
            return redirectWithParam(returnTo, "userError=missing");
        }

        String fullname = trim(rawFullname != null && !rawFullname.isBlank() ? rawFullname : rawFullNameCamel);
        User user = new User();
        user.setId(existing.getId());
        user.setUserName(existing.getUserName());
        user.setFullName(fullname);
        user.setEmail(trimOrNull(rawEmail));
        user.setPhone(trimOrNull(rawPhone));
        user.setRoleid(parseRole(rawRoleId, rawRoleName));
        user.setStatus(parseStatus(rawStatus, enabledParam, existing.getStatus()));
        user.setAvatar(existing.getAvatar());

        User current = SecurityUtils.resolveCurrentUser(req, userService);
        if (current != null && current.getId() == id) {
            user.setStatus(1);
        }

        Map<String, String> errors = new LinkedHashMap<>();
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
        if (password != null && !password.isBlank() && !ValidationUtil.isValidPassword(password)) {
            errors.put("password", "Mật khẩu mới phải từ 6 đến 100 ký tự.");
        }
        if (!errors.containsKey("email") && user.getEmail() != null && userService.checkExistEmail(user.getEmail(), id)) {
            errors.put("email", "Email đã tồn tại.");
        }
        if (!errors.containsKey("phone") && user.getPhone() != null && userService.checkExistPhone(user.getPhone(), id)) {
            errors.put("phone", "Số điện thoại đã tồn tại.");
        }

        String oldAvatar = existing.getAvatar();
        String newUploadedAvatar = null;
        if (imagesFile != null && !imagesFile.isEmpty()) {
            if (imagesFile.getSize() > 5L * 1024 * 1024) {
                errors.put("images", "Kích thước ảnh đại diện tối đa 5MB.");
            } else if (cloudinaryService != null) {
                try {
                    newUploadedAvatar = cloudinaryService.saveImageWithCloudFallback(imagesFile, "shopmvc/avatars", 500);
                    user.setAvatar(newUploadedAvatar);
                } catch (Exception e) {
                    LOGGER.warn("Không thể upload ảnh đại diện user", e);
                    errors.put("images", "Không thể lưu ảnh đại diện. Vui lòng chọn file hợp lệ.");
                }
            }
        }

        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return showForm(model, user, fullname, errors.values().iterator().next(), returnTo);
        }

        try {
            userService.update(user, password);
            if (newUploadedAvatar != null && !newUploadedAvatar.equals(oldAvatar)) {
                FileStorage.deleteQuietly(oldAvatar);
            }
            if (current != null && current.getId() == id) {
                SecurityUtils.refreshPrincipal(req, userService.get(id));
            }
            return redirectWithParam(returnTo, "userUpdated=1");
        } catch (DataAccessException e) {
            LOGGER.warn("Không thể cập nhật tài khoản", e);
            return showForm(model, user, fullname, "Không thể lưu thay đổi. Vui lòng thử lại.", returnTo);
        }
    }

    private String redirectWithParam(String returnTo, String queryParam) {
        if ("users".equalsIgnoreCase(returnTo)) {
            return "redirect:/admin/user/list?" + queryParam;
        }
        return "redirect:/admin/category/list?" + queryParam + "#users-section";
    }

    private String showForm(Model model, User user, String draftFullname, String alert, String returnTo) {
        model.addAttribute("user", user);
        model.addAttribute("formMode", "edit");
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

    private int parseId(String value) {
        if (value == null || value.isBlank()) {
            return -1;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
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

    private Integer parseStatus(String value, Boolean enabledParam, Integer fallback) {
        if (value != null && !value.isBlank()) {
            return "0".equals(value.trim()) ? 0 : 1;
        }
        if (enabledParam != null) {
            return enabledParam ? 1 : 0;
        }
        return fallback == null ? 1 : fallback;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimOrNull(String value) {
        String trimmed = trim(value);
        return trimmed.isBlank() ? null : trimmed;
    }
}
