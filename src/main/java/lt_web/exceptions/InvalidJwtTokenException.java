package lt_web.exceptions;

import org.springframework.http.HttpStatus;

/** Thrown when a JWT token is malformed, empty, or fails claim validation. */
public class InvalidJwtTokenException extends JwtAuthenticationException {
    private static final long serialVersionUID = 1L;

    public InvalidJwtTokenException(String message) {
        super(HttpStatus.UNAUTHORIZED, message, "The JWT token is invalid");
    }

    public InvalidJwtTokenException(String message, Throwable cause) {
        super(HttpStatus.UNAUTHORIZED, message, "The JWT token is invalid", cause);
    }
}
