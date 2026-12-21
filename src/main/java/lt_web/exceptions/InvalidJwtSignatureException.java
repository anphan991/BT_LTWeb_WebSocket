package lt_web.exceptions;

import org.springframework.http.HttpStatus;

/** Thrown when a JWT signature or JWS algorithm verification fails. */
public class InvalidJwtSignatureException extends JwtAuthenticationException {
    private static final long serialVersionUID = 1L;

    public InvalidJwtSignatureException(String message) {
        super(HttpStatus.UNAUTHORIZED, message, "The JWT signature is invalid");
    }

    public InvalidJwtSignatureException(String message, Throwable cause) {
        super(HttpStatus.UNAUTHORIZED, message, "The JWT signature is invalid", cause);
    }
}
