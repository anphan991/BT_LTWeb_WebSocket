package lt_web.services.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import lt_web.dto.CreateSupportConversationRequest;
import lt_web.dto.ProductDTO;
import lt_web.dto.SupportConversationDTO;
import lt_web.dto.SupportMessageDTO;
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
import lt_web.services.SupportPresenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class SupportChatServiceTest {

    @Mock
    private SupportConversationRepository conversationRepository;

    @Mock
    private SupportMessageRepository messageRepository;

    @Mock
    private ProductService productService;

    @Mock
    private ObjectProvider<SimpMessagingTemplate> messagingTemplateProvider;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private SupportPresenceService presenceService;
    private SupportChatServiceImpl service;

    @BeforeEach
    void setUp() {
        presenceService = new SupportPresenceService();
        service = new SupportChatServiceImpl(
                conversationRepository,
                messageRepository,
                productService,
                presenceService,
                messagingTemplateProvider);
    }

    @Test
    void guestCreatesConversationReceivesTokenAndBroadcastsToRoomAndAgents() {
        AtomicLong convSeq = new AtomicLong(1);
        AtomicLong msgSeq = new AtomicLong(10);
        when(conversationRepository.findByRoomCode(any())).thenReturn(Optional.empty());
        when(conversationRepository.save(any())).thenAnswer(inv -> {
            SupportConversation c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(convSeq.getAndIncrement());
            }
            return c;
        });
        when(messageRepository.save(any())).thenAnswer(inv -> {
            SupportMessage m = inv.getArgument(0);
            if (m.getId() == null) {
                m.setId(msgSeq.getAndIncrement());
            }
            return m;
        });
        when(productService.findById(5L)).thenReturn(ProductDTO.builder().id(5L).name("Áo Bomber").build());
        when(messagingTemplateProvider.getIfAvailable()).thenReturn(messagingTemplate);

        CreateSupportConversationRequest req = CreateSupportConversationRequest.builder()
                .customerName("Khách A")
                .customerEmail("khacha@example.com")
                .topic("Tư vấn sản phẩm")
                .subject("Hỏi size áo")
                .initialMessage("Cho mình hỏi size L còn không?")
                .productId(5L)
                .build();

        SupportConversationDTO created = service.createConversation(req, null, null, "");

        assertNotNull(created.getRoomCode());
        assertTrue(created.getRoomCode().startsWith("SUP-"));
        assertTrue(created.isGuest());
        assertNotNull(created.getGuestToken());
        assertEquals("Áo Bomber", created.getProductName());
        assertEquals(SupportConversationStatus.OPEN, created.getStatus());
        assertEquals(1, created.getUnreadForAgent());

        verify(messagingTemplate, atLeast(2))
                .convertAndSend(eq("/topic/support.room." + created.getRoomCode()), any(SupportMessageDTO.class));
        verify(messagingTemplate)
                .convertAndSend(eq("/topic/support.agents"), any(SupportConversationDTO.class));
        verify(messagingTemplate)
                .convertAndSend(eq("/topic/support.guest." + created.getGuestToken()), any(SupportRoomUpdateDTO.class));
    }

    @Test
    void enforcesOwnershipForCustomerAndRoleForAgentReply() {
        User owner = new User();
        owner.setId(10);
        owner.setUserName("user01");
        owner.setFullName("Nguyễn Hữu Trung");
        owner.setRoleid(5);

        User other = new User();
        other.setId(99);
        other.setUserName("other");
        other.setRoleid(5);

        User agent = new User();
        agent.setId(2);
        agent.setUserName("support");
        agent.setFullName("Trần Minh CSKH");
        agent.setRoleid(4);

        SupportConversation conv = SupportConversation.builder()
                .id(1L)
                .roomCode("SUP-TEST01")
                .customer(owner)
                .customerName(owner.getFullName())
                .topic("Hỗ trợ chung")
                .status(SupportConversationStatus.OPEN)
                .unreadForAgent(1)
                .unreadForCustomer(0)
                .build();

        when(conversationRepository.findByRoomCode("SUP-TEST01")).thenReturn(Optional.of(conv));
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any())).thenAnswer(inv -> {
            SupportMessage m = inv.getArgument(0);
            m.setId(100L);
            return m;
        });
        when(messagingTemplateProvider.getIfAvailable()).thenReturn(messagingTemplate);

        assertThrows(AccessDeniedException.class,
                () -> service.getAuthorizedConversation("SUP-TEST01", other, null, ""));

        assertThrows(AccessDeniedException.class,
                () -> service.sendAgentMessage("SUP-TEST01", "Hack reply", SupportMessageType.CHAT, other, ""));

        SupportMessageDTO agentReply = service.sendAgentMessage(
                "SUP-TEST01", "Chào bạn, shop kiểm tra giúp bạn ngay!", SupportMessageType.CHAT, agent, "");

        assertEquals(SupportSenderRole.AGENT, agentReply.getSenderRole());
        assertEquals(SupportConversationStatus.IN_PROGRESS, conv.getStatus());
        assertEquals(agent.getId(), conv.getAssignedAgent().getId());
        assertEquals(0, conv.getUnreadForAgent());
        assertEquals(1, conv.getUnreadForCustomer());
    }

    @Test
    void customerReplyOnResolvedConversationReopensIt() {
        User owner = new User();
        owner.setId(10);
        owner.setUserName("user01");
        owner.setFullName("Nguyễn Hữu Trung");
        owner.setRoleid(5);

        SupportConversation conv = SupportConversation.builder()
                .id(2L)
                .roomCode("SUP-RES01")
                .customer(owner)
                .customerName(owner.getFullName())
                .topic("Hỗ trợ chung")
                .status(SupportConversationStatus.RESOLVED)
                .unreadForAgent(0)
                .unreadForCustomer(0)
                .build();

        when(conversationRepository.findByRoomCode("SUP-RES01")).thenReturn(Optional.of(conv));
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any())).thenAnswer(inv -> {
            SupportMessage m = inv.getArgument(0);
            m.setId(200L);
            return m;
        });
        when(messagingTemplateProvider.getIfAvailable()).thenReturn(null);

        SupportMessageDTO dto = service.sendCustomerMessage(
                "SUP-RES01", "Mình cần hỏi thêm một chút ạ", SupportMessageType.CHAT, owner, null, "");

        assertEquals(SupportSenderRole.CUSTOMER, dto.getSenderRole());
        assertEquals(SupportConversationStatus.OPEN, conv.getStatus());
        assertEquals(1, conv.getUnreadForAgent());
        assertNull(dto.getSenderAvatar());
    }

    @Test
    void greetingMessageTriggersSystemAutoReplyAndOnlyAdminCanDeleteRoom() {
        User owner = new User();
        owner.setId(10);
        owner.setUserName("user01");
        owner.setFullName("Nguyễn Hữu Trung");
        owner.setRoleid(5);

        User cskh = new User();
        cskh.setId(2);
        cskh.setUserName("support");
        cskh.setRoleid(4);

        User admin = new User();
        admin.setId(1);
        admin.setUserName("admin");
        admin.setRoleid(1);

        SupportConversation conv = SupportConversation.builder()
                .id(3L)
                .roomCode("SUP-AUTO01")
                .customer(owner)
                .customerName(owner.getFullName())
                .topic("Tư vấn sản phẩm")
                .status(SupportConversationStatus.OPEN)
                .unreadForAgent(0)
                .unreadForCustomer(0)
                .build();

        AtomicLong msgSeq = new AtomicLong(300);
        when(conversationRepository.findByRoomCode("SUP-AUTO01")).thenReturn(Optional.of(conv));
        when(conversationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any())).thenAnswer(inv -> {
            SupportMessage m = inv.getArgument(0);
            m.setId(msgSeq.getAndIncrement());
            return m;
        });
        when(messagingTemplateProvider.getIfAvailable()).thenReturn(messagingTemplate);

        SupportMessageDTO sent = service.sendCustomerMessage(
                "SUP-AUTO01", "hi", SupportMessageType.CHAT, owner, null, "");
        assertEquals(SupportSenderRole.CUSTOMER, sent.getSenderRole());

        verify(messagingTemplate, atLeast(2))
                .convertAndSend(eq("/topic/support.room.SUP-AUTO01"), any(SupportMessageDTO.class));

        assertThrows(AccessDeniedException.class,
                () -> service.deleteConversation("SUP-AUTO01", cskh, ""));

        service.deleteConversation("SUP-AUTO01", admin, "");
        verify(conversationRepository).delete(conv);
    }
}
