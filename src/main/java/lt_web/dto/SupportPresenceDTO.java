package lt_web.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportPresenceDTO {
    private int onlineAgentsCount;
    private List<String> onlineAgentNames;
    private String statusLabel;
}
