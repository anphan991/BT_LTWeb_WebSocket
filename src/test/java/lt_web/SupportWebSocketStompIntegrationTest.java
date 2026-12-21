package lt_web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Type;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lt_web.dto.SupportConversationDTO;
import lt_web.dto.SupportMessageDTO;
import lt_web.dto.SupportRoomUpdateDTO;
import lt_web.dto.SupportSendMessagePayload;
import lt_web.entity.SupportMessageType;
import lt_web.entity.SupportSenderRole;
import lt_web.services.EmailService;
import lt_web.utils.CloudinaryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SupportWebSocketStompIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    @Test
    void realWebSocketStompDeliversCustomerAndAgentMessagesInRealTime() throws Exception {
        String baseUrl = "http://127.0.0.1:" + port;

        // 1. Guest creates a room over HTTP
        CookieManager guestCookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient guestHttp = HttpClient.newBuilder().cookieHandler(guestCookies).build();
        String guestCsrf = fetchCsrfToken(guestHttp, baseUrl + "/support/chat");

        HttpRequest createRoomReq = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/support/api/rooms"))
                .header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", guestCsrf)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(Map.of(
                        "customerName", "Khách Realtime",
                        "topic", "Tư vấn sản phẩm",
                        "initialMessage", "Chào shop qua WebSocket!"
                ))))
                .build();
        HttpResponse<String> createRes = guestHttp.send(createRoomReq, HttpResponse.BodyHandlers.ofString());
        assertEquals(201, createRes.statusCode());

        JsonNode createdRoom = objectMapper.readTree(createRes.body());
        String roomCode = createdRoom.get("roomCode").asString();
        String guestToken = createdRoom.get("guestToken").asString();
        assertNotNull(roomCode);
        assertNotNull(guestToken);

        // 2. Support agent logs in via formLogin to obtain authenticated JSESSIONID cookie
        CookieManager agentCookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient agentHttp = HttpClient.newBuilder()
                .cookieHandler(agentCookies)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        String agentCsrf = fetchCsrfToken(agentHttp, baseUrl + "/login");
        String formBody = "username=" + URLEncoder.encode("support", StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode("123456", StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(agentCsrf, StandardCharsets.UTF_8);
        HttpRequest loginReq = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build();
        HttpResponse<String> loginRes = agentHttp.send(loginReq, HttpResponse.BodyHandlers.ofString());
        assertEquals(302, loginRes.statusCode());

        String agentCookieHeader = buildCookieHeader(agentCookies.getCookieStore().getCookies());
        assertTrue(agentCookieHeader.contains("JSESSIONID="));

        // 3. Connect both Guest and Agent STOMP clients to /ws-support-raw
        WebSocketStompClient guestStompClient = new WebSocketStompClient(new StandardWebSocketClient());
        guestStompClient.setMessageConverter(new JacksonJsonMessageConverter());

        WebSocketStompClient agentStompClient = new WebSocketStompClient(new StandardWebSocketClient());
        agentStompClient.setMessageConverter(new JacksonJsonMessageConverter());

        BlockingQueue<SupportMessageDTO> guestInbox = new LinkedBlockingQueue<>();
        BlockingQueue<SupportConversationDTO> agentQueueEvents = new LinkedBlockingQueue<>();

        StompSession guestSession = guestStompClient.connectAsync(
                        "ws://127.0.0.1:" + port + "/ws-support-raw?guestToken=" + URLEncoder.encode(guestToken, StandardCharsets.UTF_8),
                        new StompSessionHandlerAdapter() {})
                .get(10, TimeUnit.SECONDS);

        WebSocketHttpHeaders agentHeaders = new WebSocketHttpHeaders();
        agentHeaders.add("Cookie", agentCookieHeader);
        StompSession agentSession = agentStompClient.connectAsync(
                        "ws://127.0.0.1:" + port + "/ws-support-raw",
                        agentHeaders,
                        new StompSessionHandlerAdapter() {})
                .get(10, TimeUnit.SECONDS);

        BlockingQueue<SupportRoomUpdateDTO> guestChannelEvents = new LinkedBlockingQueue<>();

        try {
            guestSession.subscribe("/topic/support.room." + roomCode, new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return SupportMessageDTO.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    guestInbox.offer((SupportMessageDTO) payload);
                }
            });

            guestSession.subscribe("/topic/support.guest." + guestToken, new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return SupportRoomUpdateDTO.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    guestChannelEvents.offer((SupportRoomUpdateDTO) payload);
                }
            });

            agentSession.subscribe("/topic/support.agents", new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return SupportConversationDTO.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    agentQueueEvents.offer((SupportConversationDTO) payload);
                }
            });

            // Allow broker subscriptions to register cleanly
            Thread.sleep(250);

            // 4. Guest sends a message via STOMP /app/support.send
            guestSession.send("/app/support.send", SupportSendMessagePayload.builder()
                    .roomCode(roomCode)
                    .content("Tin nhắn realtime từ khách")
                    .messageType(SupportMessageType.CHAT)
                    .guestToken(guestToken)
                    .build());

            SupportMessageDTO guestEcho = guestInbox.poll(5, TimeUnit.SECONDS);
            assertNotNull(guestEcho);
            assertEquals("Tin nhắn realtime từ khách", guestEcho.getContent());
            assertEquals(SupportSenderRole.CUSTOMER, guestEcho.getSenderRole());

            SupportConversationDTO queueUpdate = agentQueueEvents.poll(5, TimeUnit.SECONDS);
            assertNotNull(queueUpdate);
            assertEquals(roomCode, queueUpdate.getRoomCode());

            // 5. Agent sends a reply via STOMP /app/support.agent.send
            agentSession.send("/app/support.agent.send", SupportSendMessagePayload.builder()
                    .roomCode(roomCode)
                    .content("Chào bạn, CSKH đã nhận được câu hỏi qua WebSocket!")
                    .messageType(SupportMessageType.CHAT)
                    .build());

            SupportMessageDTO agentReply = guestInbox.poll(5, TimeUnit.SECONDS);
            assertNotNull(agentReply);
            assertEquals("Chào bạn, CSKH đã nhận được câu hỏi qua WebSocket!", agentReply.getContent());
            assertEquals(SupportSenderRole.AGENT, agentReply.getSenderRole());

            SupportRoomUpdateDTO customerUpdate = null;
            for (int i = 0; i < 4; i++) {
                SupportRoomUpdateDTO candidate = guestChannelEvents.poll(5, TimeUnit.SECONDS);
                if (candidate != null && candidate.getMessage() != null
                        && candidate.getMessage().getSenderRole() == SupportSenderRole.AGENT) {
                    customerUpdate = candidate;
                    break;
                }
            }
            assertNotNull(customerUpdate);
            assertEquals("Chào bạn, CSKH đã nhận được câu hỏi qua WebSocket!", customerUpdate.getMessage().getContent());
            assertEquals(1, customerUpdate.getConversation().getUnreadForCustomer());
        } finally {
            if (guestSession.isConnected()) {
                guestSession.disconnect();
            }
            if (agentSession.isConnected()) {
                agentSession.disconnect();
            }
            guestStompClient.stop();
            agentStompClient.stop();
        }
    }

    @Test
    void sameBrowserDualTabSupportAndUserSyncViaTabWsToken() throws Exception {
        String baseUrl = "http://127.0.0.1:" + port;
        CookieManager sharedCookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient sharedHttp = HttpClient.newBuilder()
                .cookieHandler(sharedCookies)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        // Tab 1 logs in as support -> loads /support/desk and keeps tab-scoped data-ws-token
        loginHttp(sharedHttp, baseUrl, "support", "123456");
        HttpResponse<String> forbiddenAdminHtml = sharedHttp.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/admin/support")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, forbiddenAdminHtml.statusCode());

        HttpResponse<String> adminHtml = sharedHttp.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/support/desk")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, adminHtml.statusCode());
        String supportTabToken = extractAttr(adminHtml.body(), "data-ws-token");
        assertTrue(!supportTabToken.isBlank());

        // Tab 2 in the SAME browser logs in as user01 -> overwrites JSESSIONID cookie!
        loginHttp(sharedHttp, baseUrl, "user01", "123456");
        HttpResponse<String> userHtml = sharedHttp.send(
                HttpRequest.newBuilder().uri(URI.create(baseUrl + "/support/chat")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, userHtml.statusCode());
        String userTabToken = extractAttr(userHtml.body(), "data-ws-token");
        String userId = extractAttr(userHtml.body(), "data-user-id");
        assertTrue(!userTabToken.isBlank());
        assertTrue(!userId.isBlank());

        // Connect both tabs via wsToken (even though JSESSIONID is now user01)
        WebSocketStompClient userClient = new WebSocketStompClient(new StandardWebSocketClient());
        userClient.setMessageConverter(new JacksonJsonMessageConverter());
        WebSocketStompClient supportClient = new WebSocketStompClient(new StandardWebSocketClient());
        supportClient.setMessageConverter(new JacksonJsonMessageConverter());

        BlockingQueue<SupportRoomUpdateDTO> userUpdates = new LinkedBlockingQueue<>();

        StompSession userStomp = userClient.connectAsync(
                        "ws://127.0.0.1:" + port + "/ws-support-raw?wsToken=" + URLEncoder.encode(userTabToken, StandardCharsets.UTF_8),
                        new StompSessionHandlerAdapter() {})
                .get(10, TimeUnit.SECONDS);

        StompSession supportStomp = supportClient.connectAsync(
                        "ws://127.0.0.1:" + port + "/ws-support-raw?wsToken=" + URLEncoder.encode(supportTabToken, StandardCharsets.UTF_8),
                        new StompSessionHandlerAdapter() {})
                .get(10, TimeUnit.SECONDS);

        try {
            userStomp.subscribe("/topic/support.customer." + userId, new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return SupportRoomUpdateDTO.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    userUpdates.offer((SupportRoomUpdateDTO) payload);
                }
            });

            Thread.sleep(250);

            // Support replies to SUP-DEMO01 over STOMP using supportTabToken even while JSESSIONID is user01
            supportStomp.send("/app/support.agent.send", SupportSendMessagePayload.builder()
                    .roomCode("SUP-DEMO01")
                    .content("Phản hồi đồng bộ qua tab token!")
                    .messageType(SupportMessageType.CHAT)
                    .build());

            SupportRoomUpdateDTO update = userUpdates.poll(5, TimeUnit.SECONDS);
            assertNotNull(update);
            assertEquals("SUP-DEMO01", update.getConversation().getRoomCode());
            assertEquals("Phản hồi đồng bộ qua tab token!", update.getMessage().getContent());
            assertEquals(SupportSenderRole.AGENT, update.getMessage().getSenderRole());

            // And support REST API works using Bearer supportTabToken despite JSESSIONID=user01
            HttpResponse<String> statsRes = sharedHttp.send(
                    HttpRequest.newBuilder()
                            .uri(URI.create(baseUrl + "/support/api/agent/stats"))
                            .header("Authorization", "Bearer " + supportTabToken)
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, statsRes.statusCode());
        } finally {
            if (userStomp.isConnected()) userStomp.disconnect();
            if (supportStomp.isConnected()) supportStomp.disconnect();
            userClient.stop();
            supportClient.stop();
        }
    }

    private void loginHttp(HttpClient client, String baseUrl, String username, String password) throws Exception {
        String csrf = fetchCsrfToken(client, baseUrl + "/support/chat");
        String body = "username=" + URLEncoder.encode(username, StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8);
        HttpResponse<String> res = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/login"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(302, res.statusCode());
    }

    private String extractAttr(String html, String attrName) {
        Matcher m = Pattern.compile(Pattern.quote(attrName) + "=\"([^\"]*)\"").matcher(html);
        return m.find() ? m.group(1) : "";
    }

    private String fetchCsrfToken(HttpClient client, String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url)).GET().build();
        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode());
        Matcher metaMatcher = Pattern.compile("<meta name=\"_csrf\" content=\"([^\"]+)\"").matcher(res.body());
        if (metaMatcher.find()) {
            return metaMatcher.group(1);
        }
        Matcher inputMatcher = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(res.body());
        if (inputMatcher.find()) {
            return inputMatcher.group(1);
        }
        throw new IllegalStateException("CSRF token not found on " + url);
    }

    private String buildCookieHeader(List<HttpCookie> cookies) {
        StringBuilder sb = new StringBuilder();
        for (HttpCookie cookie : cookies) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append(cookie.getName()).append("=").append(cookie.getValue());
        }
        return sb.toString();
    }
}
