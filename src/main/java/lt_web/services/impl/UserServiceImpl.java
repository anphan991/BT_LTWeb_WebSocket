package lt_web.services.impl;

import java.sql.Date;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lt_web.dto.UserDTO;
import lt_web.entity.Role;
import lt_web.entity.User;
import lt_web.mapper.UserMapper;
import lt_web.repository.IUserRepository;
import lt_web.repository.ProductJpaRepository;
import lt_web.repository.RoleRepository;
import lt_web.security.LegacyAwarePasswordEncoder;
import lt_web.services.UserService;
import lt_web.utils.PasswordHasher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserServiceImpl implements UserService {
    private final IUserRepository userRepo;
    private final RoleRepository roleRepo;
    private final UserMapper userMapper;
    private final ProductJpaRepository productRepo;
    private final PasswordEncoder passwordEncoder;

    // constructor cho unit test doc lap
    public UserServiceImpl(IUserRepository userRepo) {
        this(userRepo, null, null, null, null);
    }

    @Autowired
    public UserServiceImpl(
            IUserRepository userRepo,
            RoleRepository roleRepo,
            UserMapper userMapper,
            ProductJpaRepository productRepo,
            PasswordEncoder passwordEncoder) {
        this.userRepo = userRepo;
        this.roleRepo = roleRepo;
        this.userMapper = userMapper;
        this.productRepo = productRepo;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public User login(String username, String password) {
        User user = findByUsernameOrEmail(username);
        if (user == null || password == null) {
            return null;
        }

        if (passwordEncoder != null && passwordEncoder.matches(password, user.getPassWord())) {
            if (!LegacyAwarePasswordEncoder.isBcrypt(user.getPassWord())) {
                userRepo.updatePassword(user.getUserName(), passwordEncoder.encode(password));
            }
            return user;
        }

        if (PasswordHasher.matches(password, user.getPassWord())) {
            return user;
        }

        if (!isEncodedHash(user.getPassWord()) && password.equals(user.getPassWord())) {
            userRepo.updatePassword(user.getUserName(), encodePassword(password));
            return user;
        }
        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public User get(String username) {
        return username == null || username.isBlank() ? null : userRepo.get(username.trim());
    }

    @Override
    @Transactional(readOnly = true)
    public User get(int id) {
        return userRepo.getById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public User findByEmail(String email) {
        return email == null || email.isBlank() ? null : userRepo.findByEmail(email.trim());
    }

    @Override
    @Transactional(readOnly = true)
    public User findByUsernameOrEmail(String login) {
        if (login == null || login.isBlank()) {
            return null;
        }
        User found = userRepo.findByUsernameOrEmail(login.trim());
        if (found != null) {
            return found;
        }
        found = get(login);
        return found != null ? found : findByEmail(login);
    }

    @Override
    public boolean register(String username, String password, String email, String fullname, String phone) {
        if (checkExistUsername(username)) {
            return false;
        }
        User user = new User(email, username, fullname, password, null, 5, phone, new Date(System.currentTimeMillis()));
        user.setStatus(0);
        user.setCreatedAt(LocalDateTime.now());
        assignRoleById(user, 5);
        return create(user, password);
    }

    @Override
    public boolean activateUser(String email) {
        User user = findByEmail(email);
        if (user == null) {
            return false;
        }
        user.setStatus(1);
        userRepo.updateStatus(user.getId(), 1);
        return true;
    }

    @Override
    public boolean resetPassword(String email, String rawPassword) {
        if (email == null || email.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            return false;
        }
        User user = findByEmail(email);
        if (user == null) {
            return false;
        }
        userRepo.updatePasswordByEmail(email, encodePassword(rawPassword));
        return true;
    }

    @Override
    public boolean create(User user, String rawPassword) {
        if (user == null || rawPassword == null || rawPassword.isBlank()) {
            return false;
        }
        user.setPassWord(encodePassword(rawPassword));
        if (user.getRoleid() <= 0) {
            user.setRoleid(5);
        }
        if (user.getRole() == null) {
            assignRoleById(user, user.getRoleid());
        }
        if (user.getCreatedDate() == null) {
            user.setCreatedDate(new Date(System.currentTimeMillis()));
        }
        if (user.getCreatedAt() == null) {
            user.setCreatedAt(LocalDateTime.now());
        }
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        userRepo.insert(user);
        return true;
    }

    @Override
    public boolean update(User user, String rawPassword) {
        if (user == null || user.getId() <= 0) {
            return false;
        }
        User existing = userRepo.getById(user.getId());
        if (existing == null) {
            return false;
        }
        user.setUserName(existing.getUserName());
        if (user.getAvatar() == null || user.getAvatar().isBlank()) {
            user.setAvatar(existing.getAvatar());
        }
        user.setCreatedDate(existing.getCreatedDate());
        user.setCreatedAt(existing.getCreatedAt() != null ? existing.getCreatedAt() : LocalDateTime.now());
        user.setPassWord(rawPassword == null || rawPassword.isBlank()
                ? existing.getPassWord() : encodePassword(rawPassword));
        if (user.getRoleid() <= 0) {
            user.setRoleid(existing.getRoleid());
        }
        assignRoleById(user, user.getRoleid());
        if (user.getStatus() == null) {
            user.setStatus(existing.getStatus());
        }
        userRepo.update(user);
        return true;
    }

    @Override
    public User updateProfile(int userId, String fullName, String phone, String avatar) {
        if (userId <= 0) {
            return null;
        }
        String cleanFullName = fullName == null ? null : fullName.trim();
        String cleanPhone = phone == null || phone.isBlank() ? null : phone.trim();
        String cleanAvatar = avatar == null || avatar.isBlank() ? null : avatar.trim();
        return userRepo.updateProfile(userId, cleanFullName, cleanPhone, cleanAvatar);
    }

    @Override
    public User updateEmail(int userId, String newEmail) {
        if (userId <= 0 || newEmail == null || newEmail.isBlank()) {
            return null;
        }
        return userRepo.updateEmail(userId, newEmail.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public void delete(int id) {
        userRepo.delete(id);
    }

    @Override
    public int migrateLegacyPasswords() {
        return userRepo.migratePlaintextPasswords();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean checkExistEmail(String email) {
        return userRepo.checkExistEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean checkExistEmail(String email, int excludedId) {
        return userRepo.checkExistEmail(email, excludedId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean checkExistUsername(String username) {
        return userRepo.checkExistUsername(username);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean checkExistUsername(String username, int excludedId) {
        return userRepo.checkExistUsername(username, excludedId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean checkExistPhone(String phone) {
        return userRepo.checkExistPhone(phone);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean checkExistPhone(String phone, int excludedId) {
        return userRepo.checkExistPhone(phone, excludedId);
    }

    @Override
    public List<User> getAll() {
        try {
            migrateLegacyPasswords();
        } catch (Exception ignored) {
        }
        return userRepo.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> findAll(int page, int pageSize) {
        return userRepo.findAll(page, pageSize);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> search(String keyword, Integer roleid, int page, int pageSize) {
        return userRepo.search(keyword, roleid, page, pageSize);
    }

    @Override
    @Transactional(readOnly = true)
    public int count() {
        return userRepo.count();
    }

    @Override
    @Transactional(readOnly = true)
    public int countSearch(String keyword, Integer roleid) {
        return userRepo.countSearch(keyword, roleid);
    }

    @Override
    @Transactional(readOnly = true)
    public int countByRole(int roleid) {
        return userRepo.countByRole(roleid);
    }

    @Override
    @Transactional(readOnly = true)
    public int countByStatus(int status) {
        return userRepo.countByStatus(status);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO toDto(User user) {
        if (user == null) {
            return null;
        }
        if (userMapper != null) {
            return userMapper.toDto(user);
        }
        return UserService.super.toDto(user);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Integer, Long> countProductsByUsers() {
        Map<Integer, Long> map = new HashMap<>();
        if (productRepo == null) {
            return map;
        }
        for (Object[] row : productRepo.countProductsGroupedByUser()) {
            if (row != null && row.length >= 2 && row[0] instanceof Number uid && row[1] instanceof Number cnt) {
                map.put(uid.intValue(), cnt.longValue());
            }
        }
        return map;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserDTO> findAll(String keyword, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(size, 1);
        List<User> list = search(keyword, null, safePage, safeSize);
        long total = countSearch(keyword, null);
        Map<Integer, Long> counts = countProductsByUsers();
        List<UserDTO> dtos = list.stream().map(u -> {
            UserDTO dto = toDto(u);
            if (dto != null) {
                dto.setProductCount(counts.getOrDefault(u.getId(), 0L));
            }
            return dto;
        }).toList();
        return new PageImpl<>(dtos, PageRequest.of(safePage, safeSize), total);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDTO findById(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("User không tồn tại");
        }
        User user = get(id.intValue());
        if (user == null) {
            throw new IllegalArgumentException("User không tồn tại");
        }
        UserDTO dto = toDto(user);
        if (dto != null && productRepo != null) {
            dto.setProductCount(productRepo.countByUserId(user.getId()));
        }
        return dto;
    }

    @Override
    public UserDTO create(UserDTO dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Thông tin tài khoản không hợp lệ");
        }
        if (checkExistUsername(dto.getUsername())) {
            throw new IllegalArgumentException("Username đã tồn tại");
        }
        if (dto.getEmail() != null && !dto.getEmail().isBlank() && checkExistEmail(dto.getEmail())) {
            throw new IllegalArgumentException("Email đã tồn tại");
        }
        User entity = userMapper != null ? userMapper.toEntity(dto) : new User();
        entity.setUserName(dto.getUsername().trim());
        entity.setEmail(dto.getEmail() == null ? null : dto.getEmail().trim());
        entity.setFullName(dto.getFullName() == null ? null : dto.getFullName().trim());
        entity.setPhone(dto.getPhone() == null ? null : dto.getPhone().trim());
        entity.setEnabled(dto.isEnabled());
        int resolvedRoleId = resolveRoleId(dto.getRoleName(), dto.getRoleid());
        entity.setRoleid(resolvedRoleId);
        assignRoleById(entity, resolvedRoleId);
        create(entity, "123456");
        return toDto(entity);
    }

    @Override
    public UserDTO update(Long id, UserDTO dto) {
        if (id == null || dto == null) {
            throw new IllegalArgumentException("User không tồn tại");
        }
        User existing = get(id.intValue());
        if (existing == null) {
            throw new IllegalArgumentException("User không tồn tại");
        }
        if (dto.getEmail() != null && !dto.getEmail().isBlank() && checkExistEmail(dto.getEmail(), existing.getId())) {
            throw new IllegalArgumentException("Email đã tồn tại");
        }
        if (userMapper != null) {
            userMapper.updateEntityFromDto(dto, existing);
        } else {
            existing.setEmail(dto.getEmail());
            existing.setFullName(dto.getFullName());
            existing.setPhone(dto.getPhone());
        }
        existing.setEnabled(dto.isEnabled());
        if (dto.getRoleName() != null && !dto.getRoleName().isBlank()) {
            int resolvedRoleId = resolveRoleId(dto.getRoleName(), existing.getRoleid());
            existing.setRoleid(resolvedRoleId);
            assignRoleById(existing, resolvedRoleId);
        }
        update(existing, null);
        return toDto(get(existing.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public long countUsers() {
        return count();
    }

    @Override
    @Transactional(readOnly = true)
    public long countProducts(Long userId) {
        if (userId == null || productRepo == null) {
            return 0L;
        }
        return productRepo.countByUserId(userId.intValue());
    }

    private int resolveRoleId(String roleName, Integer fallbackRoleId) {
        if (roleName != null && !roleName.isBlank()) {
            String clean = roleName.trim().toUpperCase(Locale.ROOT).replaceFirst("^ROLE_", "");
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
        return fallbackRoleId != null && (fallbackRoleId == 1 || fallbackRoleId == 2 || fallbackRoleId == 4)
                ? fallbackRoleId
                : 5;
    }

    private String encodePassword(String rawPassword) {
        return passwordEncoder != null ? passwordEncoder.encode(rawPassword) : PasswordHasher.hash(rawPassword);
    }

    private boolean isEncodedHash(String stored) {
        return PasswordHasher.isHash(stored) || LegacyAwarePasswordEncoder.isBcrypt(stored);
    }

    private void assignRoleById(User user, int roleid) {
        if (roleRepo == null || user == null) {
            return;
        }
        String roleName = switch (roleid) {
            case 1 -> "ADMIN";
            case 2 -> "MANAGER";
            case 4 -> "CSKH";
            default -> "USER";
        };
        Role resolved = roleRepo.findByNameIgnoreCase(roleName).orElse(null);
        if (resolved != null) {
            user.setRole(resolved);
        }
    }
}
