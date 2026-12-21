package lt_web.services.impl;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import lt_web.dto.CreateSupportConversationRequest;
import lt_web.dto.ProductDTO;
import lt_web.dto.SupportConversationDTO;
import lt_web.dto.SupportMessageDTO;
import lt_web.dto.SupportPresenceDTO;
import lt_web.dto.SupportRoomUpdateDTO;
import lt_web.entity.SupportConversation;
import lt_web.entity.SupportConversationStatus;
import lt_web.entity.SupportMessage;
import lt_web.entity.SupportMessageType;
import lt_web.entity.SupportSenderRole;
import lt_web.entity.User;
import lt_web.repository.SupportConversationRepository;
import lt_web.repository.SupportMessageRepository;
import lt_web.services.ProductService;
import lt_web.services.SupportChatService;
import lt_web.services.SupportPresenceService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class SupportChatServiceImpl implements SupportChatService {
    private static final int MAX_MESSAGE_LENGTH = 2000;
    private static final int MAX_PREVIEW_LENGTH = 160;
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern GREETING_PATTERN = Pattern.compile(
            "^(hi|hello|hey|alo|chao(\\s+(ban|shop|ad|cskh))?|xin\\s+chao(\\s+(shop|ad|ban|cskh))?|"
                    + "shop\\s+oi|ad\\s+oi|cskh(\\s+oi)?|co\\s+ai(\\s+o\\s+do)?\\s+khong)(\\s+(shop|ad|oi|a|nha|nhe|ban))*$");
    private static final Pattern HELP_OPENER_PATTERN = Pattern.compile(
            "^(tu\\s+van(\\s+(giup\\s+minh|voi|shop))?|can\\s+ho\\s+tro|giup\\s+minh(\\s+voi)?|ho\\s+tro(\\s+voi)?)$");
    private static final Pattern THANKS_PATTERN = Pattern.compile(
            "^(cam\\s+on|thank(\\s+you)?|thanks|tks)(\\s+(shop|ad|ban|nhieu|nhe|nha|a))*$");

    private final SupportConversationRepository conversationRepository;
    private final SupportMessageRepository messageRepository;
    private final ProductService productService;
    private final SupportPresenceService presenceService;
    private final ObjectProvider<SimpMessagingTemplate> messagingTemplateProvider;

    public SupportChatServiceImpl(
            SupportConversationRepository conversationRepository,
            SupportMessageRepository messageRepository,
            ProductService productService,
            SupportPresenceService presenceService,
            ObjectProvider<SimpMessagingTemplate> messagingTemplateProvider) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.productService = productService;
        this.presenceService = presenceService;
        this.messagingTemplateProvider = messagingTemplateProvider;
    }

    public static boolean isSupportStaff(User user) {
        if (user == null) {
            return false;
        }
        String roleName = user.getRoleName();
        return user.getRoleid() == 1
                || user.getRoleid() == 4
                || "ADMIN".equalsIgnoreCase(roleName)
                || "CSKH".equalsIgnoreCase(roleName);
    }

    public static boolean isAdminStaff(User user) {
        if (user == null) {
            return false;
        }
        return user.getRoleid() == 1 || "ADMIN".equalsIgnoreCase(user.getRoleName());
    }

    @Override
    @Transactional
    public SupportConversationDTO createConversation(
            CreateSupportConversationRequest request,
            User actor,
            String sessionGuestToken,
            String contextPath) {
        if (request == null) {
            throw new IllegalArgumentException("Yêu cầu tạo hội thoại không hợp lệ.");
        }

        String topic = normalizeText(request.getTopic(), 80);
        if (topic == null) {
            topic = "Hỗ trợ chung";
        }
        String subject = normalizeText(request.getSubject(), 200);
        String initialMessage = normalizeText(request.getInitialMessage(), MAX_MESSAGE_LENGTH);
        if (initialMessage == null) {
            initialMessage = subject != null ? subject : ("Xin chào, tôi cần hỗ trợ về: " + topic);
        }

        String customerName;
        String customerEmail;
        String guestToken = null;
        if (actor != null) {
            customerName = firstNonBlank(actor.getFullName(), actor.getUserName(), "Khách hàng");
            customerEmail = normalizeText(actor.getEmail(), 150);
        } else {
            customerName = normalizeText(request.getCustomerName(), 120);
            if (customerName == null) {
                throw new IllegalArgumentException("Vui lòng nhập họ tên để bắt đầu chat hỗ trợ.");
            }
            customerEmail = normalizeText(request.getCustomerEmail(), 150);
            guestToken = firstNonBlank(
                    normalizeText(request.getGuestToken(), 64),
                    normalizeText(sessionGuestToken, 64),
                    generateGuestToken());
        }

        Long productId = request.getProductId();
        String productName = null;
        if (productId != null && productService != null) {
            ProductDTO product = productService.findById(productId);
            if (product != null) {
                productName = normalizeText(product.getName(), 200);
            } else {
                productId = null;
            }
        }

        LocalDateTime now = LocalDateTime.now();
        String roomCode = generateUniqueRoomCode();

        SupportConversation conversation = SupportConversation.builder()
                .roomCode(roomCode)
                .customer(actor)
                .customerName(customerName)
                .customerEmail(customerEmail)
                .guestToken(guestToken)
                .topic(topic)
                .subject(subject != null ? subject : topic)
                .productId(productId)
                .productName(productName)
                .status(SupportConversationStatus.OPEN)
                .unreadForAgent(1)
                .unreadForCustomer(0)
                .lastMessagePreview(truncatePreview(initialMessage))
                .lastMessageAt(now)
                .createdAt(now)
                .updatedAt(now)
                .build();

        conversation = conversationRepository.save(conversation);

        SupportMessage firstMessage = SupportMessage.builder()
                .conversation(conversation)
                .senderUser(actor)
                .senderRole(SupportSenderRole.CUSTOMER)
                .senderName(customerName)
                .senderAvatar(actor != null ? actor.getImages() : null)
                .messageType(SupportMessageType.CHAT)
                .content(initialMessage)
                .createdAt(now)
                .build();
        firstMessage = messageRepository.save(firstMessage);

        SupportPresenceDTO presence = presenceService != null
                ? presenceService.getPresence()
                : SupportPresenceDTO.builder().onlineAgentsCount(0).build();
        String welcomeText = presence.getOnlineAgentsCount() > 0
                ? "Chào bạn! Yêu cầu #" + roomCode + " đã được gửi. Hiện có " + presence.getOnlineAgentsCount()
                        + " nhân viên CSKH ShopSpringBoot đang trực tuyến và sẽ phản hồi bạn trong thời gian sớm nhất ạ."
                : "Chào bạn! Yêu cầu #" + roomCode + " đã được ghi nhận. Nhân viên CSKH ShopSpringBoot sẽ phản hồi bạn trong thời gian sớm nhất ạ.";

        SupportMessage welcomeMessage = SupportMessage.builder()
                .conversation(conversation)
                .senderRole(SupportSenderRole.SYSTEM)
                .senderName("Hệ thống CSKH")
                .messageType(SupportMessageType.SYSTEM)
                .content(welcomeText)
                .createdAt(now.plusNanos(1_000_000))
                .build();
        welcomeMessage = messageRepository.save(welcomeMessage);

        SupportMessageDTO firstDto = toMessageDto(firstMessage, contextPath);
        SupportMessageDTO welcomeDto = toMessageDto(welcomeMessage, contextPath);
        SupportConversationDTO agentSummaryDto = toConversationDto(conversation, contextPath, false);
        SupportConversationDTO callerDto = toConversationDto(conversation, contextPath, actor == null);
        final SupportConversation savedConv = conversation;

        publishAfterCommit(() -> {
            SimpMessagingTemplate template = messagingTemplateProvider.getIfAvailable();
            if (template != null) {
                template.convertAndSend("/topic/support.room." + roomCode, firstDto);
                template.convertAndSend("/topic/support.room." + roomCode, welcomeDto);
                template.convertAndSend("/topic/support.agents", agentSummaryDto);
                sendCustomerTopicUpdate(template, savedConv, callerDto, welcomeDto);
            }
        });

        return callerDto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportConversationDTO> listCustomerConversations(User actor, String guestToken, String contextPath) {
        if (actor != null) {
            return conversationRepository.findByCustomerIdOrderByLastMessageAtDescCreatedAtDesc(actor.getId())
                    .stream()
                    .map(c -> toConversationDto(c, contextPath, false))
                    .toList();
        }
        String cleanGuestToken = normalizeText(guestToken, 64);
        if (cleanGuestToken == null) {
            return List.of();
        }
        return conversationRepository.findByGuestTokenOrderByLastMessageAtDescCreatedAtDesc(cleanGuestToken)
                .stream()
                .map(c -> toConversationDto(c, contextPath, true))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportConversationDTO> listAgentConversations(
            SupportConversationStatus status,
            String keyword,
            String contextPath) {
        String cleanKeyword = normalizeText(keyword, 100);
        return conversationRepository.searchForAgent(status, cleanKeyword)
                .stream()
                .map(c -> toConversationDto(c, contextPath, false))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SupportConversationDTO getAuthorizedConversation(
            String roomCode,
            User actor,
            String guestToken,
            String contextPath) {
        SupportConversation conversation = loadAuthorizedConversation(roomCode, actor, guestToken, false);
        boolean includeGuestToken = actor == null && conversation.getGuestToken() != null;
        return toConversationDto(conversation, contextPath, includeGuestToken);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportMessageDTO> getMessages(
            String roomCode,
            User actor,
            String guestToken,
            String contextPath) {
        SupportConversation conversation = loadAuthorizedConversation(roomCode, actor, guestToken, false);
        return messageRepository.findByConversationIdOrderByCreatedAtAscIdAsc(conversation.getId())
                .stream()
                .map(m -> toMessageDto(m, contextPath))
                .toList();
    }

    @Override
    @Transactional
    public SupportMessageDTO sendCustomerMessage(
            String roomCode,
            String content,
            SupportMessageType messageType,
            User actor,
            String guestToken,
            String contextPath) {
        SupportConversation conversation = loadAuthorizedConversation(roomCode, actor, guestToken, false);
        String cleanContent = validateContent(content);
        SupportMessageType safeType = resolveSafeType(messageType);

        LocalDateTime now = LocalDateTime.now();
        if (conversation.getStatus() == SupportConversationStatus.RESOLVED) {
            conversation.setStatus(conversation.getAssignedAgent() != null
                    ? SupportConversationStatus.IN_PROGRESS
                    : SupportConversationStatus.OPEN);
        }
        conversation.setUnreadForAgent(conversation.getUnreadForAgent() + 1);
        conversation.setUnreadForCustomer(0);
        conversation.setLastMessagePreview(truncatePreview(cleanContent));
        conversation.setLastMessageAt(now);
        conversation.setUpdatedAt(now);
        conversation = conversationRepository.save(conversation);

        String senderName = actor != null
                ? firstNonBlank(actor.getFullName(), actor.getUserName(), conversation.getCustomerName())
                : conversation.getCustomerName();
        String senderAvatar = actor != null ? actor.getImages() : null;

        SupportMessage saved = messageRepository.save(SupportMessage.builder()
                .conversation(conversation)
                .senderUser(actor)
                .senderRole(SupportSenderRole.CUSTOMER)
                .senderName(senderName)
                .senderAvatar(senderAvatar)
                .messageType(safeType)
                .content(cleanContent)
                .createdAt(now)
                .build());

        SupportMessageDTO autoReplyDto = null;
        if (safeType == SupportMessageType.CHAT) {
            String autoReplyText = buildAutoReplyText(cleanContent);
            if (autoReplyText != null) {
                SupportMessage autoReply = messageRepository.save(SupportMessage.builder()
                        .conversation(conversation)
                        .senderRole(SupportSenderRole.SYSTEM)
                        .senderName("Hệ thống trả lời tự động")
                        .messageType(SupportMessageType.SYSTEM)
                        .content(autoReplyText)
                        .createdAt(now.plusNanos(2_000_000))
                        .build());
                autoReplyDto = toMessageDto(autoReply, contextPath);
            }
        }

        SupportMessageDTO msgDto = toMessageDto(saved, contextPath);
        SupportMessageDTO finalAutoReplyDto = autoReplyDto;
        SupportConversationDTO summaryDto = toConversationDto(conversation, contextPath, false);
        SupportConversationDTO customerDto = toConversationDto(conversation, contextPath, conversation.getCustomer() == null);
        final SupportConversation finalConversation = conversation;
        publishAfterCommit(() -> {
            SimpMessagingTemplate template = messagingTemplateProvider.getIfAvailable();
            if (template != null) {
                template.convertAndSend("/topic/support.room." + roomCode, msgDto);
                if (finalAutoReplyDto != null) {
                    template.convertAndSend("/topic/support.room." + roomCode, finalAutoReplyDto);
                }
                template.convertAndSend("/topic/support.agents", summaryDto);
                sendCustomerTopicUpdate(template, finalConversation, customerDto, msgDto);
                if (finalAutoReplyDto != null) {
                    sendCustomerTopicUpdate(template, finalConversation, customerDto, finalAutoReplyDto);
                }
            }
        });
        return msgDto;
    }

    @Override
    @Transactional
    public SupportMessageDTO sendAgentMessage(
            String roomCode,
            String content,
            SupportMessageType messageType,
            User agent,
            String contextPath) {
        if (!isSupportStaff(agent)) {
            throw new AccessDeniedException("Chỉ Quản trị viên hoặc Nhân viên CSKH mới được trả lời hỗ trợ.");
        }
        SupportConversation conversation = findByRoomCodeOrThrow(roomCode);
        String cleanContent = validateContent(content);
        SupportMessageType safeType = resolveSafeType(messageType);

        LocalDateTime now = LocalDateTime.now();
        if (conversation.getAssignedAgent() == null) {
            conversation.setAssignedAgent(agent);
        }
        if (conversation.getStatus() == SupportConversationStatus.OPEN
                || conversation.getStatus() == SupportConversationStatus.RESOLVED) {
            conversation.setStatus(SupportConversationStatus.IN_PROGRESS);
        }
        conversation.setUnreadForAgent(0);
        conversation.setUnreadForCustomer(conversation.getUnreadForCustomer() + 1);
        conversation.setLastMessagePreview(truncatePreview(cleanContent));
        conversation.setLastMessageAt(now);
        conversation.setUpdatedAt(now);
        conversation = conversationRepository.save(conversation);

        String agentName = firstNonBlank(agent.getFullName(), agent.getUserName(), "Nhân viên CSKH");
        SupportMessage saved = messageRepository.save(SupportMessage.builder()
                .conversation(conversation)
                .senderUser(agent)
                .senderRole(SupportSenderRole.AGENT)
                .senderName(agentName)
                .senderAvatar(agent.getImages())
                .messageType(safeType)
                .content(cleanContent)
                .createdAt(now)
                .build());

        SupportMessageDTO msgDto = toMessageDto(saved, contextPath);
        SupportConversationDTO summaryDto = toConversationDto(conversation, contextPath, false);
        SupportConversationDTO customerDto = toConversationDto(conversation, contextPath, conversation.getCustomer() == null);
        broadcastRoomAndAgents(conversation, msgDto, summaryDto, customerDto);
        return msgDto;
    }

    @Override
    @Transactional
    public SupportConversationDTO claimConversation(String roomCode, User agent, String contextPath) {
        if (!isSupportStaff(agent)) {
            throw new AccessDeniedException("Chỉ Quản trị viên hoặc Nhân viên CSKH mới có quyền tiếp nhận hội thoại.");
        }
        SupportConversation conversation = findByRoomCodeOrThrow(roomCode);
        LocalDateTime now = LocalDateTime.now();
        conversation.setAssignedAgent(agent);
        if (conversation.getStatus() == SupportConversationStatus.OPEN) {
            conversation.setStatus(SupportConversationStatus.IN_PROGRESS);
        }
        conversation.setUnreadForAgent(0);
        conversation.setUpdatedAt(now);

        String agentName = firstNonBlank(agent.getFullName(), agent.getUserName(), "Nhân viên CSKH");
        String systemContent = "Nhân viên " + agentName + " đã tiếp nhận yêu cầu hỗ trợ này.";
        conversation.setLastMessagePreview(truncatePreview(systemContent));
        conversation.setLastMessageAt(now);
        conversation = conversationRepository.save(conversation);

        SupportMessage sysMsg = messageRepository.save(SupportMessage.builder()
                .conversation(conversation)
                .senderUser(agent)
                .senderRole(SupportSenderRole.SYSTEM)
                .senderName("Hệ thống CSKH")
                .messageType(SupportMessageType.SYSTEM)
                .content(systemContent)
                .createdAt(now)
                .build());

        SupportMessageDTO msgDto = toMessageDto(sysMsg, contextPath);
        SupportConversationDTO summaryDto = toConversationDto(conversation, contextPath, false);
        SupportConversationDTO customerDto = toConversationDto(conversation, contextPath, conversation.getCustomer() == null);
        broadcastRoomAndAgents(conversation, msgDto, summaryDto, customerDto);
        return summaryDto;
    }

    @Override
    @Transactional
    public SupportConversationDTO updateStatus(
            String roomCode,
            SupportConversationStatus status,
            User actor,
            String guestToken,
            String contextPath) {
        if (status == null) {
            throw new IllegalArgumentException("Trạng thái hội thoại không hợp lệ.");
        }
        SupportConversation conversation = loadAuthorizedConversation(roomCode, actor, guestToken, false);
        boolean staff = isSupportStaff(actor);
        if (!staff && status == SupportConversationStatus.IN_PROGRESS) {
            throw new AccessDeniedException("Chỉ nhân viên CSKH mới có thể chuyển sang trạng thái đang hỗ trợ.");
        }
        if (conversation.getStatus() == status) {
            return toConversationDto(conversation, contextPath, actor == null);
        }

        LocalDateTime now = LocalDateTime.now();
        conversation.setStatus(status);
        if (staff && conversation.getAssignedAgent() == null && status != SupportConversationStatus.OPEN) {
            conversation.setAssignedAgent(actor);
        }
        if (status == SupportConversationStatus.RESOLVED) {
            conversation.setUnreadForAgent(0);
        }

        String actorName = actor != null
                ? firstNonBlank(actor.getFullName(), actor.getUserName(), "Người dùng")
                : conversation.getCustomerName();
        String note = switch (status) {
            case RESOLVED -> actorName + " đã đánh dấu cuộc hội thoại là Đã giải quyết.";
            case OPEN -> actorName + " đã mở lại yêu cầu hỗ trợ.";
            case IN_PROGRESS -> actorName + " đã chuyển hội thoại sang Đang hỗ trợ.";
        };
        conversation.setLastMessagePreview(truncatePreview(note));
        conversation.setLastMessageAt(now);
        conversation.setUpdatedAt(now);
        conversation = conversationRepository.save(conversation);

        SupportMessage sysMsg = messageRepository.save(SupportMessage.builder()
                .conversation(conversation)
                .senderUser(actor)
                .senderRole(SupportSenderRole.SYSTEM)
                .senderName("Hệ thống CSKH")
                .messageType(SupportMessageType.SYSTEM)
                .content(note)
                .createdAt(now)
                .build());

        SupportMessageDTO msgDto = toMessageDto(sysMsg, contextPath);
        SupportConversationDTO summaryDto = toConversationDto(conversation, contextPath, false);
        SupportConversationDTO customerDto = toConversationDto(conversation, contextPath, conversation.getCustomer() == null);
        broadcastRoomAndAgents(conversation, msgDto, summaryDto, customerDto);
        return toConversationDto(conversation, contextPath, actor == null);
    }

    @Override
    @Transactional
    public SupportConversationDTO markAsRead(
            String roomCode,
            boolean asAgent,
            User actor,
            String guestToken,
            String contextPath) {
        if (asAgent && !isSupportStaff(actor)) {
            throw new AccessDeniedException("Không có quyền đánh dấu đã đọc cho nhân viên CSKH.");
        }
        SupportConversation conversation = loadAuthorizedConversation(roomCode, actor, guestToken, asAgent);
        if (asAgent) {
            if (conversation.getUnreadForAgent() > 0) {
                conversation.setUnreadForAgent(0);
                conversation = conversationRepository.save(conversation);
                SupportConversationDTO summaryDto = toConversationDto(conversation, contextPath, false);
                publishAfterCommit(() -> {
                    SimpMessagingTemplate template = messagingTemplateProvider.getIfAvailable();
                    if (template != null) {
                        template.convertAndSend("/topic/support.agents", summaryDto);
                    }
                });
            }
        } else if (conversation.getUnreadForCustomer() > 0) {
            conversation.setUnreadForCustomer(0);
            conversation = conversationRepository.save(conversation);
        }
        return toConversationDto(conversation, contextPath, actor == null);
    }

    @Override
    @Transactional
    public void deleteConversation(String roomCode, User admin, String contextPath) {
        if (!isAdminStaff(admin)) {
            throw new AccessDeniedException("Chỉ Quản trị viên (Admin) mới có quyền xóa hội thoại hỗ trợ.");
        }
        SupportConversation conversation = findByRoomCodeOrThrow(roomCode);
        String deletedCode = conversation.getRoomCode();
        Integer customerId = conversation.getCustomer() != null ? conversation.getCustomer().getId() : null;
        String guestToken = conversation.getGuestToken();

        conversationRepository.delete(conversation);

        publishAfterCommit(() -> {
            SimpMessagingTemplate template = messagingTemplateProvider.getIfAvailable();
            if (template == null) {
                return;
            }
            Map<String, Object> deletedEvent = new LinkedHashMap<>();
            deletedEvent.put("roomCode", deletedCode);
            deletedEvent.put("deleted", true);
            template.convertAndSend("/topic/support.agents", (Object) deletedEvent);
            SupportRoomUpdateDTO update = SupportRoomUpdateDTO.builder()
                    .deletedRoomCode(deletedCode)
                    .build();
            if (customerId != null) {
                template.convertAndSend("/topic/support.customer." + customerId, update);
            }
            if (guestToken != null && !guestToken.isBlank()) {
                template.convertAndSend("/topic/support.guest." + guestToken, update);
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getAgentStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("openCount", conversationRepository.countByStatus(SupportConversationStatus.OPEN));
        stats.put("inProgressCount", conversationRepository.countByStatus(SupportConversationStatus.IN_PROGRESS));
        stats.put("resolvedCount", conversationRepository.countByStatus(SupportConversationStatus.RESOLVED));
        stats.put("totalUnreadForAgent", conversationRepository.sumUnreadForAgent());
        SupportPresenceDTO presence = presenceService != null
                ? presenceService.getPresence()
                : SupportPresenceDTO.builder().onlineAgentsCount(0).build();
        stats.put("onlineAgentsCount", presence.getOnlineAgentsCount());
        stats.put("statusLabel", presence.getStatusLabel());
        return stats;
    }

    private SupportConversation loadAuthorizedConversation(
            String roomCode,
            User actor,
            String guestToken,
            boolean requireStaff) {
        SupportConversation conversation = findByRoomCodeOrThrow(roomCode);
        boolean staff = isSupportStaff(actor);
        if (requireStaff && !staff) {
            throw new AccessDeniedException("Bạn không có quyền thực hiện thao tác nhân viên CSKH.");
        }
        if (staff) {
            return conversation;
        }
        if (actor != null && conversation.getCustomer() != null
                && conversation.getCustomer().getId() == actor.getId()) {
            return conversation;
        }
        String cleanToken = normalizeText(guestToken, 64);
        if (cleanToken != null && conversation.getGuestToken() != null
                && cleanToken.equals(conversation.getGuestToken())) {
            return conversation;
        }
        throw new AccessDeniedException("Bạn không có quyền truy cập phòng hỗ trợ này.");
    }

    private SupportConversation findByRoomCodeOrThrow(String roomCode) {
        String clean = normalizeText(roomCode, 32);
        if (clean == null) {
            throw new IllegalArgumentException("Mã phòng hỗ trợ không hợp lệ.");
        }
        return conversationRepository.findByRoomCode(clean)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy cuộc hội thoại: " + clean));
    }

    private void broadcastRoomAndAgents(
            SupportConversation conversation,
            SupportMessageDTO messageDto,
            SupportConversationDTO agentSummaryDto,
            SupportConversationDTO customerDto) {
        String roomCode = conversation.getRoomCode();
        publishAfterCommit(() -> {
            SimpMessagingTemplate template = messagingTemplateProvider.getIfAvailable();
            if (template != null) {
                template.convertAndSend("/topic/support.room." + roomCode, messageDto);
                template.convertAndSend("/topic/support.agents", agentSummaryDto);
                sendCustomerTopicUpdate(template, conversation, customerDto, messageDto);
            }
        });
    }

    private void sendCustomerTopicUpdate(
            SimpMessagingTemplate template,
            SupportConversation conversation,
            SupportConversationDTO customerDto,
            SupportMessageDTO messageDto) {
        if (template == null || conversation == null || customerDto == null) {
            return;
        }
        SupportRoomUpdateDTO update = SupportRoomUpdateDTO.builder()
                .conversation(customerDto)
                .message(messageDto)
                .build();
        if (conversation.getCustomer() != null) {
            template.convertAndSend("/topic/support.customer." + conversation.getCustomer().getId(), update);
        }
        if (conversation.getGuestToken() != null && !conversation.getGuestToken().isBlank()) {
            template.convertAndSend("/topic/support.guest." + conversation.getGuestToken(), update);
        }
    }

    private void publishAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private SupportConversationDTO toConversationDto(
            SupportConversation c,
            String contextPath,
            boolean includeGuestToken) {
        User customer = c.getCustomer();
        User agent = c.getAssignedAgent();
        return SupportConversationDTO.builder()
                .id(c.getId())
                .roomCode(c.getRoomCode())
                .customerId(customer != null ? customer.getId() : null)
                .customerUsername(customer != null ? customer.getUserName() : null)
                .customerName(c.getCustomerName())
                .customerEmail(c.getCustomerEmail())
                .customerAvatar(customer != null ? resolveAvatarUrl(contextPath, customer.getImages()) : null)
                .guest(customer == null)
                .guestToken(includeGuestToken ? c.getGuestToken() : null)
                .assignedAgentId(agent != null ? agent.getId() : null)
                .assignedAgentName(agent != null ? firstNonBlank(agent.getFullName(), agent.getUserName()) : null)
                .assignedAgentUsername(agent != null ? agent.getUserName() : null)
                .topic(c.getTopic())
                .subject(c.getSubject())
                .productId(c.getProductId())
                .productName(c.getProductName())
                .status(c.getStatus())
                .statusLabel(c.getStatus() != null ? c.getStatus().getLabel() : "")
                .unreadForAgent(c.getUnreadForAgent())
                .unreadForCustomer(c.getUnreadForCustomer())
                .lastMessagePreview(c.getLastMessagePreview())
                .lastMessageAt(c.getLastMessageAt())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }

    private SupportMessageDTO toMessageDto(SupportMessage m, String contextPath) {
        User sender = m.getSenderUser();
        String rawAvatar = m.getSenderAvatar() != null ? m.getSenderAvatar() : (sender != null ? sender.getImages() : null);
        return SupportMessageDTO.builder()
                .id(m.getId())
                .roomCode(m.getConversation().getRoomCode())
                .senderUserId(sender != null ? sender.getId() : null)
                .senderUsername(sender != null ? sender.getUserName() : null)
                .senderRole(m.getSenderRole())
                .senderName(m.getSenderName())
                .senderAvatar(resolveAvatarUrl(contextPath, rawAvatar))
                .messageType(m.getMessageType())
                .content(m.getContent())
                .createdAt(m.getCreatedAt())
                .build();
    }

    private static SupportMessageType resolveSafeType(SupportMessageType requested) {
        if (requested == SupportMessageType.PRODUCT_REF) {
            return SupportMessageType.PRODUCT_REF;
        }
        return SupportMessageType.CHAT;
    }

    private static String validateContent(String content) {
        String clean = normalizeText(content, MAX_MESSAGE_LENGTH);
        if (clean == null) {
            throw new IllegalArgumentException("Nội dung tin nhắn không được để trống.");
        }
        return clean;
    }

    private static String truncatePreview(String text) {
        if (text == null) {
            return "";
        }
        String singleLine = text.replaceAll("\\s+", " ").trim();
        return singleLine.length() <= MAX_PREVIEW_LENGTH
                ? singleLine
                : singleLine.substring(0, MAX_PREVIEW_LENGTH - 3) + "...";
    }

    private static String normalizeText(String raw, int maxLen) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private String generateUniqueRoomCode() {
        for (int i = 0; i < 6; i++) {
            String candidate = "SUP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
            if (conversationRepository.findByRoomCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        return "SUP-" + Long.toHexString(System.nanoTime()).toUpperCase();
    }

    private static String generateGuestToken() {
        return "gst_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String buildAutoReplyText(String rawContent) {
        String normalized = normalizeForAutoReply(rawContent);
        if (normalized.isEmpty()) {
            return null;
        }
        SupportPresenceDTO presence = presenceService != null ? presenceService.getPresence() : null;
        int onlineCount = presence != null ? presence.getOnlineAgentsCount() : 0;
        String agentPromise = onlineCount > 0
                ? "nhân viên CSKH đang trực tuyến và sẽ phản hồi bạn trong thời gian sớm nhất ạ."
                : "nhân viên CSKH sẽ phản hồi bạn trong thời gian sớm nhất ạ.";

        if (GREETING_PATTERN.matcher(normalized).matches() || HELP_OPENER_PATTERN.matcher(normalized).matches()) {
            return "Chào bạn! Tin nhắn của bạn đã được hệ thống ghi nhận, " + agentPromise;
        }
        if (THANKS_PATTERN.matcher(normalized).matches()) {
            return "Cảm ơn bạn đã liên hệ ShopSpringBoot! Nếu cần hỗ trợ thêm, bạn cứ nhắn lại bất kỳ lúc nào nhé.";
        }
        if (normalized.contains("ship") || normalized.contains("giao hang") || normalized.contains("van chuyen")) {
            return "Hệ thống đã ghi nhận câu hỏi vận chuyển của bạn (Shop hỗ trợ giao nhanh 24-48 giờ). "
                    + "Nhân viên CSKH sẽ phản hồi chi tiết trong thời gian sớm nhất ạ.";
        }
        if (normalized.contains("bao hanh") || normalized.contains("doi tra")) {
            return "Hệ thống đã ghi nhận yêu cầu bảo hành/đổi trả của bạn. "
                    + "Nhân viên CSKH sẽ kiểm tra và phản hồi bạn trong thời gian sớm nhất ạ.";
        }
        if (normalized.contains("con hang") || normalized.contains("gia bao nhieu") || normalized.contains("bao nhieu tien")) {
            return "Hệ thống đã ghi nhận câu hỏi về giá và tồn kho của bạn. "
                    + "Nhân viên CSKH sẽ kiểm tra và phản hồi bạn trong thời gian sớm nhất ạ.";
        }
        return null;
    }

    private static String normalizeForAutoReply(String raw) {
        if (raw == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        String noMarks = COMBINING_MARKS.matcher(decomposed).replaceAll("");
        String asciiFold = noMarks.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
        return asciiFold.replaceAll("[!?.,~:;\"'()]+", " ").replaceAll("\\s+", " ").trim();
    }

    private static String resolveAvatarUrl(String contextPath, String rawAvatar) {
        if (rawAvatar == null || rawAvatar.isBlank()) {
            return null;
        }
        String trimmed = rawAvatar.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String prefix = contextPath == null ? "" : contextPath;
        return prefix + "/image?fname=" + URLEncoder.encode(trimmed, StandardCharsets.UTF_8);
    }
}
