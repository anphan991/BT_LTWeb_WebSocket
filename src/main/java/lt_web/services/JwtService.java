package lt_web.services;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import lt_web.exceptions.ExpiredJwtTokenException;
import lt_web.exceptions.InvalidJwtSignatureException;
import lt_web.exceptions.InvalidJwtTokenException;
import lt_web.exceptions.JwtAuthenticationException;
import lt_web.models.JwtInspectionResponse;
import lt_web.security.CustomUserDetails;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/**
 * Service tao va xac thuc JSON Web Token su dung thu vien Nimbus JOSE + JWT (RFC 7515 / 7519).
 */
@Service
public class JwtService {
    private static final String KEY_ID = "shopspringboot-hs256";
    private static final int MIN_HS256_BYTES = 32;

    private final long jwtExpiration;
    private final String jwtIssuer;
    private final OctetSequenceKey signingJwk;

    @Autowired
    public JwtService(
            @Value("${security.jwt.secret-key:3cfa76ef14937c1c0ea519f8fc057a80fcd04a7420f8e8bcd0a7567c272e007b}") String secretKey,
            @Value("${security.jwt.expiration-time:3600000}") long jwtExpiration,
            @Value("${security.jwt.issuer:ShopSpringBoot}") String jwtIssuer) {
        this.jwtExpiration = jwtExpiration;
        this.jwtIssuer = (jwtIssuer == null || jwtIssuer.isBlank()) ? "ShopSpringBoot" : jwtIssuer.trim();
        byte[] secretBytes = resolveSecretKeyBytes(secretKey);
        this.signingJwk = new OctetSequenceKey.Builder(secretBytes)
                .algorithm(JWSAlgorithm.HS256)
                .keyID(KEY_ID)
                .build();
    }

    public String extractUsername(String token) {
        return extractClaim(token, JWTClaimsSet::getSubject);
    }

    public <T> T extractClaim(String token, Function<JWTClaimsSet, T> claimsResolver) {
        final JWTClaimsSet claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public String generateToken(UserDetails userDetails) {
        Map<String, Object> extraClaims = new LinkedHashMap<>();
        if (userDetails instanceof CustomUserDetails cud) {
            if (cud.getId() != null) {
                extraClaims.put("uid", cud.getId());
            }
            if (cud.getEmail() != null && !cud.getEmail().isBlank()) {
                extraClaims.put("email", cud.getEmail());
            }
            if (cud.getFullName() != null && !cud.getFullName().isBlank()) {
                extraClaims.put("name", cud.getFullName());
            }
            if (cud.getRoleName() != null && !cud.getRoleName().isBlank()) {
                extraClaims.put("role", cud.getRoleName());
            }
        }
        return generateToken(extraClaims, userDetails);
    }

    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return buildToken(extraClaims, userDetails, jwtExpiration);
    }

    public long getExpirationTime() {
        return jwtExpiration;
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        if (userDetails == null || userDetails.getUsername() == null) {
            return false;
        }
        try {
            JWTClaimsSet claims = extractAllClaims(token);
            String subject = claims.getSubject();
            return subject != null && subject.equals(userDetails.getUsername());
        } catch (JwtAuthenticationException ex) {
            return false;
        }
    }

    public JWTClaimsSet extractAllClaims(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidJwtTokenException("JWT token is missing or empty");
        }
        SignedJWT signedJWT = parseSignedJwt(token);
        verifySignatureAndAlgorithm(signedJWT);

        JWTClaimsSet claims;
        try {
            claims = signedJWT.getJWTClaimsSet();
        } catch (ParseException ex) {
            throw new InvalidJwtTokenException("Failed to parse JWT claims", ex);
        }

        Date expiration = claims.getExpirationTime();
        if (expiration == null || !expiration.after(new Date())) {
            throw new ExpiredJwtTokenException("JWT token expired at " + expiration);
        }

        if (claims.getIssuer() != null && !jwtIssuer.equals(claims.getIssuer())) {
            throw new InvalidJwtTokenException("Invalid JWT issuer");
        }

        if (claims.getSubject() == null || claims.getSubject().isBlank()) {
            throw new InvalidJwtTokenException("JWT subject is missing");
        }

        return claims;
    }

    public JwtInspectionResponse inspectToken(String token) {
        if (token == null || token.isBlank()) {
            return JwtInspectionResponse.builder()
                    .valid(false)
                    .signatureValid(false)
                    .expired(false)
                    .error("Token is empty")
                    .build();
        }
        try {
            SignedJWT signedJWT = SignedJWT.parse(token.trim());
            JWSHeader header = signedJWT.getHeader();
            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();

            boolean algMatches = JWSAlgorithm.HS256.equals(header.getAlgorithm());
            boolean signatureMatches = false;
            if (algMatches) {
                JWSVerifier verifier = new MACVerifier(signingJwk);
                signatureMatches = signedJWT.verify(verifier);
            }

            Date exp = claims.getExpirationTime();
            boolean expired = exp == null || !exp.after(new Date());
            boolean valid = algMatches && signatureMatches && !expired
                    && (claims.getIssuer() == null || jwtIssuer.equals(claims.getIssuer()))
                    && claims.getSubject() != null && !claims.getSubject().isBlank();

            String error = null;
            if (!algMatches) {
                error = "Unsupported JWT algorithm: " + header.getAlgorithm();
            } else if (!signatureMatches) {
                error = "The JWT signature is invalid";
            } else if (expired) {
                error = "The JWT token has expired";
            }

            return JwtInspectionResponse.builder()
                    .valid(valid)
                    .signatureValid(signatureMatches)
                    .expired(expired)
                    .algorithm(header.getAlgorithm() != null ? header.getAlgorithm().getName() : null)
                    .type(header.getType() != null ? header.getType().getType() : null)
                    .keyId(header.getKeyID())
                    .subject(claims.getSubject())
                    .issuer(claims.getIssuer())
                    .issuedAt(claims.getIssueTime())
                    .expiresAt(exp)
                    .header(header.toJSONObject())
                    .claims(claims.toJSONObject())
                    .error(error)
                    .build();
        } catch (ParseException | JOSEException ex) {
            return JwtInspectionResponse.builder()
                    .valid(false)
                    .signatureValid(false)
                    .expired(false)
                    .error("The JWT token is invalid: " + ex.getMessage())
                    .build();
        }
    }

    private String buildToken(Map<String, Object> extraClaims, UserDetails userDetails, long expiration) {
        long nowMillis = System.currentTimeMillis();
        Date issuedAt = new Date(nowMillis);
        Date expiresAt = new Date(nowMillis + expiration);

        JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                .subject(userDetails.getUsername())
                .issuer(jwtIssuer)
                .issueTime(issuedAt)
                .expirationTime(expiresAt)
                .jwtID(UUID.randomUUID().toString());

        if (extraClaims != null) {
            extraClaims.forEach(claimsBuilder::claim);
        }

        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(JOSEObjectType.JWT)
                .keyID(signingJwk.getKeyID())
                .build();

        SignedJWT signedJWT = new SignedJWT(header, claimsBuilder.build());
        try {
            JWSSigner signer = new MACSigner(signingJwk);
            signedJWT.sign(signer);
            return signedJWT.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Could not sign JWT with Nimbus MACSigner", ex);
        }
    }

    private SignedJWT parseSignedJwt(String token) {
        try {
            return SignedJWT.parse(token.trim());
        } catch (ParseException ex) {
            throw new InvalidJwtTokenException("Malformed JWT token", ex);
        }
    }

    private void verifySignatureAndAlgorithm(SignedJWT signedJWT) {
        JWSAlgorithm algorithm = signedJWT.getHeader().getAlgorithm();
        if (!JWSAlgorithm.HS256.equals(algorithm)) {
            throw new InvalidJwtSignatureException("Unsupported JWT algorithm: " + algorithm);
        }
        try {
            JWSVerifier verifier = new MACVerifier(signingJwk);
            if (!signedJWT.verify(verifier)) {
                throw new InvalidJwtSignatureException("JWT signature verification failed");
            }
        } catch (JOSEException ex) {
            throw new InvalidJwtSignatureException("JWT signature verification error", ex);
        }
    }

    private static byte[] resolveSecretKeyBytes(String rawSecret) {
        if (rawSecret == null || rawSecret.isBlank()) {
            throw new IllegalStateException("security.jwt.secret-key must not be blank");
        }
        String trimmed = rawSecret.trim();
        try {
            byte[] decoded = Base64.getDecoder().decode(trimmed);
            if (decoded.length >= MIN_HS256_BYTES) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // Fall through to UTF-8 / SHA-256 derivation when secret is not valid Base64.
        }
        byte[] utf8Bytes = trimmed.getBytes(StandardCharsets.UTF_8);
        if (utf8Bytes.length >= MIN_HS256_BYTES) {
            return utf8Bytes;
        }
        try {
            return MessageDigest.getInstance("SHA-256").digest(utf8Bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
