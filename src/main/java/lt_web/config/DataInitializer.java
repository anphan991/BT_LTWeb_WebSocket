package lt_web.config;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDateTime;
import lt_web.entity.Category;
import lt_web.entity.Product;
import lt_web.entity.Role;
import lt_web.entity.SupportConversation;
import lt_web.entity.SupportConversationStatus;
import lt_web.entity.SupportMessage;
import lt_web.entity.SupportMessageType;
import lt_web.entity.SupportSenderRole;
import lt_web.entity.User;
import lt_web.repository.CategoryJpaRepository;
import lt_web.repository.ProductJpaRepository;
import lt_web.repository.RoleRepository;
import lt_web.repository.SupportConversationRepository;
import lt_web.repository.SupportMessageRepository;
import lt_web.repository.UserJpaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

// khoi tao roles, tai khoan mau, danh muc va san pham mau khi ung dung chay
@Configuration
public class DataInitializer {

    @Bean
    @Transactional
    CommandLineRunner initSecurityData(
            RoleRepository roleRepository,
            UserJpaRepository userRepository,
            CategoryJpaRepository categoryRepository,
            ProductJpaRepository productRepository,
            SupportConversationRepository supportConversationRepository,
            SupportMessageRepository supportMessageRepository,
            PasswordEncoder passwordEncoder,
            @Value("${ADMIN_EMAIL:24162004@student.hcmute.edu.vn}") String adminEmail,
            @Value("${ADMIN_PASSWORD:123456}") String adminPassword) {
        return args -> {
            Role adminRole = ensureRole(roleRepository, "ADMIN");
            Role managerRole = ensureRole(roleRepository, "MANAGER");
            Role cskhRole = ensureRole(roleRepository, "CSKH");
            Role userRole = ensureRole(roleRepository, "USER");

            User admin = userRepository.findFirstByUserName("admin").orElse(null);
            if (admin == null) {
                admin = new User();
                admin.setUserName("admin");
                admin.setEmail(adminEmail.toLowerCase());
                admin.setFullName("Phan Khánh An");
                admin.setPassWord(passwordEncoder.encode(adminPassword));
                admin.setAvatar(GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR);
                admin.setPhone("0901234567");
                admin.setCreatedDate(new Date(System.currentTimeMillis()));
                admin.setCreatedAt(LocalDateTime.now());
                admin.setStatus(1);
                admin.setRole(adminRole);
                admin = userRepository.save(admin);
            } else {
                boolean changed = false;
                if (admin.getRole() == null) {
                    admin.setRole(adminRole);
                    changed = true;
                }
                if (admin.getAvatar() == null || admin.getAvatar().isBlank()) {
                    admin.setAvatar(GlobalTemplateAdvice.DEFAULT_STUDENT_AVATAR);
                    changed = true;
                }
                if (admin.getFullName() == null || admin.getFullName().isBlank()) {
                    admin.setFullName("Phan Khánh An");
                    changed = true;
                }
                if (changed) {
                    admin = userRepository.save(admin);
                }
            }

            User user01 = userRepository.findFirstByUserName("user01").orElse(null);
            if (user01 == null) {
                user01 = new User();
                user01.setUserName("user01");
                user01.setEmail("user01@gmail.com");
                user01.setFullName("Nguyễn Hữu Trung");
                user01.setPassWord(passwordEncoder.encode("123456"));
                user01.setAvatar("default-men.svg");
                user01.setPhone("0909888777");
                user01.setCreatedDate(new Date(System.currentTimeMillis()));
                user01.setCreatedAt(LocalDateTime.now());
                user01.setStatus(1);
                user01.setRole(userRole);
                user01 = userRepository.save(user01);
            }

            User supportAgent = userRepository.findFirstByUserName("support").orElse(null);
            if (supportAgent == null) {
                supportAgent = new User();
                supportAgent.setUserName("support");
                supportAgent.setEmail("support@shopspringboot.local");
                supportAgent.setFullName("Trần Minh CSKH");
                supportAgent.setPassWord(passwordEncoder.encode("123456"));
                supportAgent.setAvatar("default-women.svg");
                supportAgent.setPhone("0903666888");
                supportAgent.setCreatedDate(new Date(System.currentTimeMillis()));
                supportAgent.setCreatedAt(LocalDateTime.now());
                supportAgent.setStatus(1);
                supportAgent.setRole(cskhRole);
                supportAgent = userRepository.save(supportAgent);
            } else if (supportAgent.getRoleid() != 4 || !"CSKH".equalsIgnoreCase(supportAgent.getRoleName())) {
                supportAgent.setRole(cskhRole);
                supportAgent = userRepository.save(supportAgent);
            }

            // gan role cho cac user cu neu role_id bi null
            for (User existing : userRepository.findAll()) {
                if (existing.getRole() == null) {
                    if (existing.getRoleid() == 1) {
                        existing.setRole(adminRole);
                    } else if (existing.getRoleid() == 2) {
                        existing.setRole(managerRole);
                    } else if (existing.getRoleid() == 4) {
                        existing.setRole(cskhRole);
                    } else {
                        existing.setRole(userRole);
                    }
                    userRepository.save(existing);
                }
            }

            if (categoryRepository.count() == 0) {
                Category men = new Category();
                men.setCatename("Quần Áo Nam");
                men.setIcon("default-men.svg");
                categoryRepository.save(men);

                Category women = new Category();
                women.setCatename("Quần Áo Nữ");
                women.setIcon("default-women.svg");
                categoryRepository.save(women);

                Category tech = new Category();
                tech.setCatename("Phụ Kiện Công Nghệ");
                tech.setIcon("default-category.svg");
                categoryRepository.save(tech);
            }

            if (productRepository.count() == 0) {
                Category defaultCat = categoryRepository.findAll().stream().findFirst().orElse(null);

                productRepository.save(Product.builder()
                        .name("Áo Khoác Bomber UTEShop")
                        .description("Áo khoác bomber chất liệu kaki thoáng mát, form rộng trẻ trung.")
                        .price(new BigDecimal("450000"))
                        .quantity(25)
                        .images("default-men.svg")
                        .status(1)
                        .createdAt(LocalDateTime.now().minusHours(4))
                        .user(admin)
                        .category(defaultCat)
                        .build());

                productRepository.save(Product.builder()
                        .name("Đầm Dự Tiệc Thanh Lịch")
                        .description("Thiết kế tinh tế, tôn dáng cho các buổi tiệc và sự kiện.")
                        .price(new BigDecimal("690000"))
                        .quantity(15)
                        .images("default-women.svg")
                        .status(1)
                        .createdAt(LocalDateTime.now().minusHours(2))
                        .user(admin)
                        .category(defaultCat)
                        .build());

                productRepository.save(Product.builder()
                        .name("Balo Laptop Chống Sốc 15.6 inch")
                        .description("Ngăn chống sốc dày dặn, chất liệu trượt nước dành cho sinh viên IT.")
                        .price(new BigDecimal("380000"))
                        .quantity(40)
                        .images("default-product.svg")
                        .status(1)
                        .createdAt(LocalDateTime.now().minusHours(1))
                        .user(user01)
                        .category(defaultCat)
                        .build());
            }

            if (supportConversationRepository.count() == 0) {
                Product sampleProduct = productRepository.findAll().stream().findFirst().orElse(null);
                LocalDateTime baseTime = LocalDateTime.now();

                SupportConversation openConv = supportConversationRepository.save(SupportConversation.builder()
                        .roomCode("SUP-DEMO01")
                        .customer(user01)
                        .customerName(user01.getFullName())
                        .customerEmail(user01.getEmail())
                        .topic("Tư vấn sản phẩm")
                        .subject("Hỏi size và chất liệu Áo Khoác Bomber UTEShop")
                        .productId(sampleProduct != null ? sampleProduct.getId() : null)
                        .productName(sampleProduct != null ? sampleProduct.getName() : "Áo Khoác Bomber UTEShop")
                        .status(SupportConversationStatus.OPEN)
                        .unreadForAgent(1)
                        .unreadForCustomer(0)
                        .lastMessagePreview("Chào shop, mình cao 1m72 nặng 65kg thì mặc size L vừa không ạ?")
                        .lastMessageAt(baseTime.minusMinutes(12))
                        .createdAt(baseTime.minusMinutes(14))
                        .updatedAt(baseTime.minusMinutes(12))
                        .build());

                supportMessageRepository.save(SupportMessage.builder()
                        .conversation(openConv)
                        .senderUser(user01)
                        .senderRole(SupportSenderRole.CUSTOMER)
                        .senderName(user01.getFullName())
                        .senderAvatar(user01.getImages())
                        .messageType(SupportMessageType.CHAT)
                        .content("Chào shop, mình cao 1m72 nặng 65kg thì mặc size L vừa không ạ?")
                        .createdAt(baseTime.minusMinutes(12))
                        .build());

                supportMessageRepository.save(SupportMessage.builder()
                        .conversation(openConv)
                        .senderRole(SupportSenderRole.SYSTEM)
                        .senderName("Hệ thống CSKH")
                        .messageType(SupportMessageType.SYSTEM)
                        .content("Yêu cầu #SUP-DEMO01 đã được ghi nhận. Nhân viên CSKH ShopSpringBoot sẽ phản hồi bạn sớm nhất.")
                        .createdAt(baseTime.minusMinutes(11))
                        .build());

                SupportConversation resolvedConv = supportConversationRepository.save(SupportConversation.builder()
                        .roomCode("SUP-DEMO02")
                        .customer(user01)
                        .customerName(user01.getFullName())
                        .customerEmail(user01.getEmail())
                        .assignedAgent(supportAgent)
                        .topic("Tài khoản và Bảo mật")
                        .subject("Hướng dẫn cập nhật email nhận OTP")
                        .status(SupportConversationStatus.RESOLVED)
                        .unreadForAgent(0)
                        .unreadForCustomer(0)
                        .lastMessagePreview("Cảm ơn bạn, bạn chỉ cần vào Hồ sơ cá nhân > Đổi email và xác nhận OTP 6 số nhé!")
                        .lastMessageAt(baseTime.minusHours(2))
                        .createdAt(baseTime.minusHours(3))
                        .updatedAt(baseTime.minusHours(2))
                        .build());

                supportMessageRepository.save(SupportMessage.builder()
                        .conversation(resolvedConv)
                        .senderUser(user01)
                        .senderRole(SupportSenderRole.CUSTOMER)
                        .senderName(user01.getFullName())
                        .senderAvatar(user01.getImages())
                        .messageType(SupportMessageType.CHAT)
                        .content("Shop cho mình hỏi cách đổi email nhận mã OTP trong hồ sơ với ạ?")
                        .createdAt(baseTime.minusHours(3))
                        .build());

                supportMessageRepository.save(SupportMessage.builder()
                        .conversation(resolvedConv)
                        .senderUser(supportAgent)
                        .senderRole(SupportSenderRole.AGENT)
                        .senderName(supportAgent.getFullName())
                        .senderAvatar(supportAgent.getImages())
                        .messageType(SupportMessageType.CHAT)
                        .content("Cảm ơn bạn, bạn chỉ cần vào Hồ sơ cá nhân > Đổi email và xác nhận OTP 6 số nhé!")
                        .createdAt(baseTime.minusHours(2))
                        .build());
            }
        };
    }

    private Role ensureRole(RoleRepository roleRepository, String name) {
        return roleRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> roleRepository.save(new Role(name)));
    }
}
