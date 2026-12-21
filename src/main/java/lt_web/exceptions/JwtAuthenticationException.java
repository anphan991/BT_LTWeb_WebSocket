package lt_web.exceptions;

import org.springframework.http.HttpStatus;

/** Base runtime exception for JWT parsing, signature verification, and expiration errors. */
public abstract class JwtAuthenticationException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final HttpStatus status;
    private final String description;

    protected JwtAuthenticationException(HttpStatus status, String message, String description) {
        super(message);
        this.status = status;
        this.description = description;
    }

    protected JwtAuthenticationException(HttpStatus status, String message, String description, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.description = description;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }
}
