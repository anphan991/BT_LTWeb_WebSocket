package lt_web.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lt_web.dto.CreateSupportConversationRequest;
import lt_web.dto.ProductDTO;
import lt_web.dto.SupportConversationDTO;
import lt_web.dto.SupportMessageDTO;
import lt_web.dto.SupportPresenceDTO;
import lt_web.dto.SupportSendMessagePayload;
import lt_web.entity.SupportConversationStatus;
import lt_web.entity.User;
import lt_web.security.CustomUserDetails;
import lt_web.security.SecurityUtils;
import lt_web.services.JwtService;
import lt_web.services.ProductService;
import lt_web.services.SupportChatService;
import lt_web.services.SupportPresenceService;
import lt_web.services.UserService;
import lt_web.utils.AdminAccess;
import lt_web.utils.Constant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@RequiredArgsConstructor
public class SupportChatController {
    private static final List<String> SUPPORT_TOPICS = List.of(
            "Tư vấn sản phẩm",
            "Đơn hàng và Thanh toán",
            "Tài khoản và Bảo mật",
            "Khiếu nại và Bảo hành",
            "Hỗ trợ chung"
    );

    private static final List<String> QUICK_REPLIES = List.of(
            "Chào bạn! ShopSpringBoot đã tiếp nhận yêu cầu và đang kiểm tra giúp bạn ngay.",
            "Sản phẩm này hiện vẫn còn hàng và hỗ trợ giao nhanh trong 24-48 giờ ạ.",
            "Bạn vui lòng cung cấp thêm mã sản phẩm hoặc mô tả chi tiết để mình hỗ trợ chính xác hơn nhé!",
            "Để đổi email hoặc mật khẩu, bạn vào mục Hồ sơ cá nhân và xác thực mã OTP 6 chữ số.",
            "Cảm ơn bạn đã liên hệ ShopSpringBoot! Nếu cần hỗ trợ thêm, bạn cứ nhắn lại cho shop nhé."
    );

    private final SupportChatService supportChatService;
    private final SupportPresenceService presenceService;
    private final UserService userService;
    private final ProductService productService;
    private final JwtService jwtService;

    @GetMapping({"/support", "/support/chat"})
    public String customerSupportPage(
            @RequestParam(value = "room", required = false) String roomCode,
            @RequestParam(value = "productId", required = false) Long productId,
            HttpServletRequest request,
            Model model) {
        User currentUser = SecurityUtils.resolveCurrentUser(request, userService);
        ProductDTO selectedProduct = null;
        if (productId != null && productService != null) {
            selectedProduct = productService.findById(productId);
        }
        List<ProductDTO> quickProducts = productService != null ? productService.findLatest(8) : List.of();
        SupportPresenceDTO presence = presenceService.getPresence();

        model.addAttribute("topics", SUPPORT_TOPICS);
        model.addAttribute("initialRoomCode", roomCode != null ? roomCode.trim() : "");
        model.addAttribute("selectedProduct", selectedProduct);
        model.addAttribute("quickProducts", quickProducts);
        model.addAttribute("supportPresence", presence);
        model.addAttribute("guestToken", resolveGuestToken(null, null, request));
        model.addAttribute("isAuthenticatedCustomer", currentUser != null);
        model.addAttribute("currentUserId", currentUser != null ? currentUser.getId() : null);
        model.addAttribute("pageSupportToken", issuePageToken(currentUser));
        return Constant.View.SUPPORT_CHAT;
    }

    @GetMapping({"/support/desk", "/cskh"})
    public String cskhSupportDesk(
            @RequestParam(value = "room", required = false) String roomCode,
            HttpServletRequest request,
            Model model) {
        populateDeskModel(roomCode, request, model, false);
        return Constant.View.SUPPORT_DESK;
    }

    @GetMapping("/admin/support")
    public String adminSupportDesk(
            @RequestParam(value = "room", required = false) String roomCode,
            HttpServletRequest request,
            Model model) {
        populateDeskModel(roomCode, request, model, true);
        return Constant.View.ADMIN_SUPPORT;
    }

    private void populateDeskModel(String roomCode, HttpServletRequest request, Model model, boolean isAdminDesk) {
        User currentUser = SecurityUtils.resolveCurrentUser(request, userService);
        model.addAttribute("initialRoomCode", roomCode != null ? roomCode.trim() : "");
        model.addAttribute("quickReplies", QUICK_REPLIES);
        model.addAttribute("supportStats", supportChatService.getAgentStats());
        model.addAttribute("supportPresence", presenceService.getPresence());
        model.addAttribute("pageSupportToken", issuePageToken(currentUser));
        model.addAttribute("isAdminDesk", isAdminDesk && AdminAccess.isAdmin(request));
    }

    @GetMapping("/support/api/session-token")
    @ResponseBody
    public Map<String, Object> getSessionSupportToken(HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        Map<String, Object> res = new LinkedHashMap<>();
        if (currentUser == null) {
            res.put("authenticated", false);
            res.put("token", "");
            res.put("userId", null);
            return res;
        }
        res.put("authenticated", true);
        res.put("token", issuePageToken(currentUser));
        res.put("userId", currentUser.getId());
        res.put("username", currentUser.getUserName());
        return res;
    }

    @GetMapping("/support/api/presence")
    @ResponseBody
    public SupportPresenceDTO getPresence() {
        return presenceService.getPresence();
    }

    @GetMapping("/support/api/products")
    @ResponseBody
    public List<Map<String, Object>> listQuickProducts(
            @RequestParam(value = "keyword", required = false) String keyword,
            HttpServletRequest request) {
        if (productService == null) {
            return List.of();
        }
        String ctx = request.getContextPath() == null ? "" : request.getContextPath();
        return productService.search(keyword, null, null, 0, 8)
                .getContent()
                .stream()
                .map(p -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", p.getId());
                    item.put("name", p.getName());
                    item.put("price", p.getPrice());
                    item.put("quantity", p.getQuantity());
                    item.put("categoryName", p.getCategoryName());
                    String rawImg = p.getImageUrl();
                    String imgUrl;
                    if (rawImg == null || rawImg.isBlank()) {
                        imgUrl = ctx + "/image?fname=default-product.svg";
                    } else if (rawImg.startsWith("http://") || rawImg.startsWith("https://")) {
                        imgUrl = rawImg;
                    } else {
                        imgUrl = ctx + "/image?fname=" + URLEncoder.encode(rawImg, StandardCharsets.UTF_8);
                    }
                    item.put("imageUrl", imgUrl);
                    return item;
                })
                .toList();
    }

    @GetMapping("/support/api/rooms")
    @ResponseBody
    public List<SupportConversationDTO> listCustomerRooms(
            @RequestHeader(value = "X-Support-Guest-Token", required = false) String headerGuestToken,
            @RequestParam(value = "guestToken", required = false) String paramGuestToken,
            HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        String guestToken = resolveGuestToken(headerGuestToken, paramGuestToken, request);
        return supportChatService.listCustomerConversations(currentUser, guestToken, request.getContextPath());
    }

    @PostMapping("/support/api/rooms")
    @ResponseBody
    public ResponseEntity<SupportConversationDTO> createCustomerRoom(
            @Valid @RequestBody CreateSupportConversationRequest body,
            @RequestHeader(value = "X-Support-Guest-Token", required = false) String headerGuestToken,
            HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        String sessionToken = resolveGuestToken(headerGuestToken, body != null ? body.getGuestToken() : null, request);
        SupportConversationDTO created = supportChatService.createConversation(
                body,
                currentUser,
                sessionToken,
                request.getContextPath());
        if (currentUser == null && created.getGuestToken() != null && !created.getGuestToken().isBlank()) {
            HttpSession session = request.getSession(true);
            session.setAttribute(Constant.SESSION_SUPPORT_GUEST_TOKEN, created.getGuestToken());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/support/api/rooms/{roomCode}")
    @ResponseBody
    public SupportConversationDTO getCustomerRoom(
            @PathVariable String roomCode,
            @RequestHeader(value = "X-Support-Guest-Token", required = false) String headerGuestToken,
            @RequestParam(value = "guestToken", required = false) String paramGuestToken,
            HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        String guestToken = resolveGuestToken(headerGuestToken, paramGuestToken, request);
        return supportChatService.getAuthorizedConversation(roomCode, currentUser, guestToken, request.getContextPath());
    }

    @GetMapping("/support/api/rooms/{roomCode}/messages")
    @ResponseBody
    public List<SupportMessageDTO> getRoomMessages(
            @PathVariable String roomCode,
            @RequestHeader(value = "X-Support-Guest-Token", required = false) String headerGuestToken,
            @RequestParam(value = "guestToken", required = false) String paramGuestToken,
            HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        String guestToken = resolveGuestToken(headerGuestToken, paramGuestToken, request);
        return supportChatService.getMessages(roomCode, currentUser, guestToken, request.getContextPath());
    }

    @PostMapping("/support/api/rooms/{roomCode}/messages")
    @ResponseBody
    public ResponseEntity<SupportMessageDTO> postCustomerMessage(
            @PathVariable String roomCode,
            @Valid @RequestBody SupportSendMessagePayload body,
            @RequestHeader(value = "X-Support-Guest-Token", required = false) String headerGuestToken,
            HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        String guestToken = resolveGuestToken(headerGuestToken, body != null ? body.getGuestToken() : null, request);
        SupportMessageDTO saved = supportChatService.sendCustomerMessage(
                roomCode,
                body.getContent(),
                body.getMessageType(),
                currentUser,
                guestToken,
                request.getContextPath());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping("/support/api/rooms/{roomCode}/read")
    @ResponseBody
    public SupportConversationDTO markCustomerRead(
            @PathVariable String roomCode,
            @RequestHeader(value = "X-Support-Guest-Token", required = false) String headerGuestToken,
            @RequestParam(value = "guestToken", required = false) String paramGuestToken,
            HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        String guestToken = resolveGuestToken(headerGuestToken, paramGuestToken, request);
        return supportChatService.markAsRead(roomCode, false, currentUser, guestToken, request.getContextPath());
    }

    @PatchMapping("/support/api/rooms/{roomCode}/status")
    @ResponseBody
    public SupportConversationDTO updateCustomerRoomStatus(
            @PathVariable String roomCode,
            @RequestBody Map<String, String> body,
            @RequestHeader(value = "X-Support-Guest-Token", required = false) String headerGuestToken,
            HttpServletRequest request) {
        User currentUser = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        String guestToken = resolveGuestToken(headerGuestToken, body != null ? body.get("guestToken") : null, request);
        SupportConversationStatus nextStatus = parseStatus(body != null ? body.get("status") : null);
        return supportChatService.updateStatus(roomCode, nextStatus, currentUser, guestToken, request.getContextPath());
    }

    @GetMapping("/support/api/agent/rooms")
    @ResponseBody
    public List<SupportConversationDTO> listAgentRooms(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword,
            HttpServletRequest request) {
        SupportConversationStatus parsed = (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status))
                ? null
                : parseStatus(status);
        return supportChatService.listAgentConversations(parsed, keyword, request.getContextPath());
    }

    @GetMapping("/support/api/agent/stats")
    @ResponseBody
    public Map<String, Object> getAgentStats() {
        return supportChatService.getAgentStats();
    }

    @PostMapping("/support/api/agent/rooms/{roomCode}/claim")
    @ResponseBody
    public SupportConversationDTO claimRoom(@PathVariable String roomCode, HttpServletRequest request) {
        User agent = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        return supportChatService.claimConversation(roomCode, agent, request.getContextPath());
    }

    @PostMapping("/support/api/agent/rooms/{roomCode}/messages")
    @ResponseBody
    public ResponseEntity<SupportMessageDTO> postAgentMessage(
            @PathVariable String roomCode,
            @Valid @RequestBody SupportSendMessagePayload body,
            HttpServletRequest request) {
        User agent = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        SupportMessageDTO saved = supportChatService.sendAgentMessage(
                roomCode,
                body.getContent(),
                body.getMessageType(),
                agent,
                request.getContextPath());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping("/support/api/agent/rooms/{roomCode}/read")
    @ResponseBody
    public SupportConversationDTO markAgentRead(@PathVariable String roomCode, HttpServletRequest request) {
        User agent = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        return supportChatService.markAsRead(roomCode, true, agent, null, request.getContextPath());
    }

    @PatchMapping("/support/api/agent/rooms/{roomCode}/status")
    @ResponseBody
    public SupportConversationDTO updateAgentRoomStatus(
            @PathVariable String roomCode,
            @RequestBody Map<String, String> body,
            HttpServletRequest request) {
        User agent = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        SupportConversationStatus nextStatus = parseStatus(body != null ? body.get("status") : null);
        return supportChatService.updateStatus(roomCode, nextStatus, agent, null, request.getContextPath());
    }

    @DeleteMapping("/support/api/admin/rooms/{roomCode}")
    @ResponseBody
    public Map<String, Object> deleteRoomByAdmin(
            @PathVariable String roomCode,
            HttpServletRequest request) {
        User admin = SecurityUtils.resolveCurrentUserWithoutSessionSync(request, userService);
        supportChatService.deleteConversation(roomCode, admin, request.getContextPath());
        return Map.of("deleted", true, "roomCode", roomCode);
    }

    private String issuePageToken(User user) {
        if (user == null || jwtService == null) {
            return "";
        }
        try {
            return jwtService.generateToken(CustomUserDetails.from(user));
        } catch (Exception ignored) {
            return "";
        }
    }

    private String resolveGuestToken(String headerToken, String paramOrBodyToken, HttpServletRequest request) {
        if (headerToken != null && !headerToken.isBlank()) {
            return headerToken.trim();
        }
        if (paramOrBodyToken != null && !paramOrBodyToken.isBlank()) {
            return paramOrBodyToken.trim();
        }
        if (request != null) {
            HttpSession session = request.getSession(false);
            if (session != null && session.getAttribute(Constant.SESSION_SUPPORT_GUEST_TOKEN) instanceof String s
                    && !s.isBlank()) {
                return s.trim();
            }
        }
        return null;
    }

    private SupportConversationStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Trạng thái hội thoại không được để trống.");
        }
        try {
            return SupportConversationStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Trạng thái không hợp lệ: " + raw);
        }
    }
}
