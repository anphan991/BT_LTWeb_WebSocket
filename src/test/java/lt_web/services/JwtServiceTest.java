package lt_web.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.PlainHeader;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.util.Date;
import lt_web.exceptions.ExpiredJwtTokenException;
import lt_web.exceptions.InvalidJwtSignatureException;
import lt_web.exceptions.InvalidJwtTokenException;
import lt_web.models.JwtInspectionResponse;
import lt_web.security.CustomUserDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceTest {
    private static final String TEST_SECRET = "3cfa76ef14937c1c0ea519f8fc057a80fcd04a7420f8e8bcd0a7567c272e007b";

    private JwtService jwtService;
    private CustomUserDetails userDetails;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(TEST_SECRET, 3600000L, "ShopSpringBoot");
        userDetails = new CustomUserDetails(
                10,
                "user01",
                "user01@gmail.com",
                "encoded",
                "Nguyễn Hữu Trung",
                "default-men.svg",
                "USER",
                5,
                true,
                "0909888777"
        );
    }

    @Test
    void generateAndVerifyNimbusSignedJwtWorks() throws Exception {
        String token = jwtService.generateToken(userDetails);
        assertNotNull(token);
        assertEquals(3, token.split("\\.").length);

        SignedJWT parsed = SignedJWT.parse(token);
        assertEquals(JWSAlgorithm.HS256, parsed.getHeader().getAlgorithm());
        assertEquals("JWT", parsed.getHeader().getType().getType());

        assertEquals("user01", jwtService.extractUsername(token));
        assertTrue(jwtService.isTokenValid(token, userDetails));

        JWTClaimsSet claims = jwtService.extractAllClaims(token);
        assertEquals("ShopSpringBoot", claims.getIssuer());
        assertEquals("user01@gmail.com", claims.getStringClaim("email"));
        assertEquals("Nguyễn Hữu Trung", claims.getStringClaim("name"));
        assertEquals("USER", claims.getStringClaim("role"));

        JwtInspectionResponse inspection = jwtService.inspectToken(token);
        assertTrue(inspection.isValid());
        assertTrue(inspection.isSignatureValid());
        assertFalse(inspection.isExpired());
        assertEquals("HS256", inspection.getAlgorithm());
    }

    @Test
    void tamperedSignatureAndMalformedAndAlgNoneTokensAreRejected() {
        String token = jwtService.generateToken(userDetails);
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + ".tamperedSignatureValue";

        assertFalse(jwtService.isTokenValid(tampered, userDetails));
        assertThrows(InvalidJwtSignatureException.class, () -> jwtService.extractAllClaims(tampered));

        assertThrows(InvalidJwtTokenException.class, () -> jwtService.extractAllClaims("dfdfdfdfd"));

        JWTClaimsSet plainClaims = new JWTClaimsSet.Builder()
                .subject("user01")
                .issuer("ShopSpringBoot")
                .expirationTime(new Date(System.currentTimeMillis() + 60000))
                .build();
        String unsignedJwt = new PlainJWT(new PlainHeader(), plainClaims).serialize();
        assertThrows(InvalidJwtTokenException.class, () -> jwtService.extractAllClaims(unsignedJwt));
    }

    @Test
    void expiredTokenThrowsExpiredJwtTokenException() {
        JwtService shortLivedService = new JwtService(TEST_SECRET, -5000L, "ShopSpringBoot");
        String expiredToken = shortLivedService.generateToken(userDetails);

        assertFalse(jwtService.isTokenValid(expiredToken, userDetails));
        assertThrows(ExpiredJwtTokenException.class, () -> jwtService.extractAllClaims(expiredToken));

        JwtInspectionResponse inspection = jwtService.inspectToken(expiredToken);
        assertFalse(inspection.isValid());
        assertTrue(inspection.isSignatureValid());
        assertTrue(inspection.isExpired());
    }
}
