package lt_web.models;

import java.util.Date;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Structured Nimbus JOSE+JWT inspection details for the interactive JWT console. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JwtInspectionResponse {
    private boolean valid;
    private boolean signatureValid;
    private boolean expired;
    private String algorithm;
    private String type;
    private String keyId;
    private String subject;
    private String issuer;
    private Date issuedAt;
    private Date expiresAt;
    private Map<String, Object> header;
    private Map<String, Object> claims;
    private String error;
}
