package lt_web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import lt_web.entity.Product;
import lt_web.repository.ProductJpaRepository;
import lt_web.services.EmailService;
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
class SupportChatIntegrationTest {

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductJpaRepository productJpaRepository;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    @Test
    void customerSupportViewsAndGuestAndAgentLifecycleWorkEndToEnd() throws Exception {
        // 1. Landing page renders widget and /support/chat renders portal synchronously
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("supportWidgetRoot")))
                .andExpect(content().string(containsString("Hỗ trợ CSKH")));

        mockMvc.perform(get("/support/chat"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Trung tâm Hỗ trợ Khách hàng Trực tuyến")))
                .andExpect(content().string(containsString("sockjs.min.js")))
                .andExpect(content().string(containsString("stomp.min.js")));

        // 2. Guest creates conversation via REST API
        MvcResult createResult = mockMvc.perform(post("/support/api/rooms")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerName", "Khách Hàng Test",
                                "customerEmail", "guest@test.local",
                                "topic", "Đơn hàng và Thanh toán",
                                "subject", "Kiểm tra thanh toán",
                                "initialMessage", "Xin chào, mình cần kiểm tra đơn hàng vừa đặt."
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerName").value("Khách Hàng Test"))
                .andExpect(jsonPath("$.guest").value(true))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String roomCode = createdJson.get("roomCode").asString();
        String guestToken = createdJson.get("guestToken").asString();
        assertNotNull(roomCode);
        assertFalse(guestToken.isBlank());

        // Wrong guestToken cannot read messages -> 403 ProblemDetail
        mockMvc.perform(get("/support/api/rooms/{roomCode}/messages", roomCode)
                        .header("X-Support-Guest-Token", "gst_invalid"))
                .andExpect(status().isForbidden());

        // Valid guestToken reads initial + system welcome message
        mockMvc.perform(get("/support/api/rooms/{roomCode}/messages", roomCode)
                        .header("X-Support-Guest-Token", guestToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("Xin chào, mình cần kiểm tra đơn hàng vừa đặt."))
                .andExpect(jsonPath("$[1].senderRole").value("SYSTEM"));

        // 3. Regular user01 cannot access /admin/support or /support/api/agent/**
        MockHttpSession userSession = loginAs("user01", "123456");
        mockMvc.perform(get("/admin/support").session(userSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/support/api/agent/rooms").session(userSession))
                .andExpect(status().isForbidden());

        // user01 sees their seeded room SUP-DEMO01 on /support/api/rooms
        mockMvc.perform(get("/support/api/rooms").session(userSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SUP-DEMO01")));

        // 4. Support CSKH ("support") uses /support/desk (no Admin menus/routes), cannot access /admin/** or delete rooms
        MockHttpSession supportSession = loginAs("support", "123456");
        mockMvc.perform(get("/waiting").session(supportSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/support/desk"));

        mockMvc.perform(get("/admin/support").session(supportSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/category/list").session(supportSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/dashboard").session(supportSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/support/api/admin/rooms/{roomCode}", roomCode)
                        .session(supportSession)
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/support/desk").session(supportSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Quầy Chăm sóc Khách hàng (CSKH)")))
                .andExpect(content().string(containsString("btnAgentClaim")))
                .andExpect(content().string(containsString("agentMessageInput")))
                .andExpect(content().string(containsString("support-admin.js")))
                .andExpect(content().string(not(containsString("bi-person-gear"))))
                .andExpect(content().string(not(containsString("btnAgentDelete"))))
                .andExpect(content().string(not(containsString("Gửi qua STOMP"))))
                .andExpect(content().string(not(containsString("Kênh STOMP đang lắng nghe"))))
                .andExpect(content().string(not(containsString("qua WebSocket STOMP"))))
                .andExpect(content().string(not(containsString("Đang kết nối WebSocket"))));

        MvcResult tokenRes = mockMvc.perform(get("/support/api/session-token").session(supportSession))
                .andExpect(status().isOk())
                .andReturn();
        String supportJwt = objectMapper.readTree(tokenRes.getResponse().getContentAsString()).get("token").asText();
        String supportSessionId = supportSession.getId();

        MvcResult bearerRoomsRes = mockMvc.perform(get("/support/api/agent/rooms")
                        .session(supportSession)
                        .header("Authorization", "Bearer " + supportJwt))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(roomCode)))
                .andReturn();
        assertEquals(supportSessionId, supportSession.getId());
        assertEquals(false, supportSession.isInvalid());
        assertEquals(null, bearerRoomsRes.getResponse().getHeader("Set-Cookie"));

        mockMvc.perform(get("/profile").session(supportSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nhân viên CSKH")))
                .andExpect(content().string(containsString("Về Quầy CSKH")));

        mockMvc.perform(get("/support/api/agent/rooms").session(supportSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(roomCode)));

        mockMvc.perform(post("/support/api/agent/rooms/{roomCode}/claim", roomCode)
                        .session(supportSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignedAgentUsername").value("support"));

        mockMvc.perform(post("/support/api/agent/rooms/{roomCode}/messages", roomCode)
                        .session(supportSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", roomCode,
                                "content", "Chào bạn, nhân viên CSKH đã tiếp nhận và đang kiểm tra ạ!"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderRole").value("AGENT"));

        // Guest sends "hi" -> triggers system auto-reply
        mockMvc.perform(post("/support/api/rooms/{roomCode}/messages", roomCode)
                        .header("X-Support-Guest-Token", guestToken)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "roomCode", roomCode,
                                "content", "hi",
                                "guestToken", guestToken
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderRole").value("CUSTOMER"));

        // Guest clicks a product link without login -> public detail renders 200 OK (does not kick to /login)
        List<Product> seededProducts = productJpaRepository.findAll();
        if (!seededProducts.isEmpty()) {
            Long pid = seededProducts.get(0).getId();
            mockMvc.perform(get("/products/{id}", pid))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(seededProducts.get(0).getName())));
        }

        // Guest sees both the agent reply and automatic system response in room messages
        MvcResult msgListRes = mockMvc.perform(get("/support/api/rooms/{roomCode}/messages", roomCode)
                        .header("X-Support-Guest-Token", guestToken))
                .andExpect(status().isOk())
                .andReturn();
        String msgBody = msgListRes.getResponse().getContentAsString();
        assertTrue(msgBody.contains("Chào bạn, nhân viên CSKH đã tiếp nhận và đang kiểm tra ạ!"));
        assertTrue(msgBody.contains("sẽ phản hồi bạn trong thời gian sớm nhất"));

        // Agent marks resolved
        mockMvc.perform(patch("/support/api/agent/rooms/{roomCode}/status", roomCode)
                        .session(supportSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        MvcResult statsRes = mockMvc.perform(get("/support/api/agent/stats").session(supportSession))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode statsJson = objectMapper.readTree(statsRes.getResponse().getContentAsString());
        assertEquals(0, statsJson.get("totalUnreadForAgent").asInt() >= 0 ? 0 : -1);

        // 5. Admin ("admin") has access to /admin/support and can delete support conversations
        MockHttpSession adminSession = loginAs("admin", "123456");
        mockMvc.perform(get("/admin/support").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("admin-workspace")))
                .andExpect(content().string(containsString("Quản lý Chăm sóc Khách hàng Trực tuyến")))
                .andExpect(content().string(containsString("btnAgentDelete")));

        mockMvc.perform(delete("/support/api/admin/rooms/{roomCode}", roomCode)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));

        // 6. Background /error?wsToken or unauthorized /admin/support saved request never hijacks user01 login
        MockHttpSession staleSession = new MockHttpSession();
        mockMvc.perform(get("/admin/support")
                        .session(staleSession)
                        .header("Accept", "text/html"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/error")
                        .session(staleSession)
                        .param("wsToken", "stale.jwt.token"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/login")
                        .session(staleSession)
                        .with(csrf())
                        .param("username", "user01")
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waiting"));
    }

    private MockHttpSession loginAs(String username, String password) throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("username", username)
                        .param("password", password))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }
}
