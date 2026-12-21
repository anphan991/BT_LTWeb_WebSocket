package lt_web.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lt_web.dto.SupportPresenceDTO;
import lt_web.entity.User;
import org.springframework.stereotype.Service;

@Service
public class SupportPresenceService {
    private record AgentSession(Integer userId, String username, String fullName) {
    }

    private final ConcurrentHashMap<String, AgentSession> onlineAgentSessions = new ConcurrentHashMap<>();

    public void markAgentConnected(String sessionId, User user) {
        if (sessionId == null || sessionId.isBlank() || user == null) {
            return;
        }
        String displayName = (user.getFullName() != null && !user.getFullName().isBlank())
                ? user.getFullName()
                : user.getUserName();
        onlineAgentSessions.put(sessionId, new AgentSession(user.getId(), user.getUserName(), displayName));
    }

    public boolean markSessionDisconnected(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        return onlineAgentSessions.remove(sessionId) != null;
    }

    public SupportPresenceDTO getPresence() {
        Map<Integer, String> uniqueAgents = new LinkedHashMap<>();
        for (AgentSession session : onlineAgentSessions.values()) {
            if (session.userId() != null) {
                uniqueAgents.putIfAbsent(session.userId(), session.fullName());
            }
        }
        List<String> names = new ArrayList<>(uniqueAgents.values());
        int count = names.size();
        String label = count > 0
                ? "Có " + count + " nhân viên CSKH đang trực tuyến"
                : "Đang tiếp nhận tin nhắn hỗ trợ 24/7";
        return SupportPresenceDTO.builder()
                .onlineAgentsCount(count)
                .onlineAgentNames(names)
                .statusLabel(label)
                .build();
    }
}
