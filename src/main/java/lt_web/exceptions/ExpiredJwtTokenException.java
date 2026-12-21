package lt_web.exceptions;

import org.springframework.http.HttpStatus;

/** Thrown when a JWT token has passed its expiration timestamp. */
public class ExpiredJwtTokenException extends JwtAuthenticationException {
    private static final long serialVersionUID = 1L;

    public ExpiredJwtTokenException(String message) {
        super(HttpStatus.UNAUTHORIZED, message, "The JWT token has expired");
    }
}
