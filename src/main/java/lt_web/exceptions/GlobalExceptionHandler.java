package lt_web.exceptions;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Xu ly ngoai le tap trung cho JWT REST API va tra ve ProblemDetail (RFC 9457) theo chuan HTTP status.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BadCredentialsException.class)
    public ProblemDetail handleBadCredentials(BadCredentialsException exception, HttpServletRequest request) {
        ProblemDetail errorDetail = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(HttpStatus.UNAUTHORIZED.value()),
                exception.getMessage());
        errorDetail.setTitle("Unauthorized");
        errorDetail.setInstance(safeInstance(request));
        errorDetail.setProperty("description", "The username or password is incorrect");
        return errorDetail;
    }

    @ExceptionHandler(AccountStatusException.class)
    public ProblemDetail handleAccountStatus(AccountStatusException exception, HttpServletRequest request) {
        ProblemDetail errorDetail = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(HttpStatus.FORBIDDEN.value()),
                exception.getMessage());
        errorDetail.setTitle("Forbidden");
        errorDetail.setInstance(safeInstance(request));
        errorDetail.setProperty("description", "The account is locked");
        return errorDetail;
    }

    @ExceptionHandler(JwtAuthenticationException.class)
    public ProblemDetail handleJwtException(JwtAuthenticationException exception, HttpServletRequest request) {
        ProblemDetail errorDetail = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(exception.getStatus().value()),
                exception.getMessage());
        errorDetail.setTitle(exception.getStatus().getReasonPhrase());
        errorDetail.setInstance(safeInstance(request));
        errorDetail.setProperty("description", exception.getDescription());
        return errorDetail;
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException exception, HttpServletRequest request) {
        if (!isApiRequest(request)) {
            throw exception;
        }
        ProblemDetail errorDetail = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(HttpStatus.UNAUTHORIZED.value()),
                exception.getMessage());
        errorDetail.setTitle("Unauthorized");
        errorDetail.setInstance(safeInstance(request));
        errorDetail.setProperty("description", "Authentication token is missing or invalid");
        return errorDetail;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException exception, HttpServletRequest request) {
        if (!isApiRequest(request)) {
            throw exception;
        }
        ProblemDetail errorDetail = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(HttpStatus.FORBIDDEN.value()),
                exception.getMessage());
        errorDetail.setTitle("Forbidden");
        errorDetail.setInstance(safeInstance(request));
        errorDetail.setProperty("description", "You are not authorized to access this resource");
        return errorDetail;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException exception, HttpServletRequest request) {
        if (!isApiRequest(request)) {
            throw exception;
        }
        ProblemDetail errorDetail = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(HttpStatus.BAD_REQUEST.value()),
                exception.getMessage());
        errorDetail.setTitle("Bad Request");
        errorDetail.setInstance(safeInstance(request));
        errorDetail.setProperty("description", exception.getMessage());
        return errorDetail;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleSecurityException(Exception exception, HttpServletRequest request) throws Exception {
        if (!isApiRequest(request)) {
            throw exception;
        }
        LOGGER.warn("API exception on {}", request != null ? request.getRequestURI() : "unknown", exception);
        ProblemDetail errorDetail = ProblemDetail.forStatusAndDetail(
                HttpStatusCode.valueOf(HttpStatus.INTERNAL_SERVER_ERROR.value()),
                exception.getMessage());
        errorDetail.setTitle("Internal Server Error");
        errorDetail.setInstance(safeInstance(request));
        errorDetail.setProperty("description", "Unknown internal server error.");
        return errorDetail;
    }

    private URI safeInstance(HttpServletRequest request) {
        if (request == null || request.getRequestURI() == null || request.getRequestURI().isBlank()) {
            return null;
        }
        return URI.create(request.getRequestURI());
    }

    private boolean isApiRequest(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        String path = (ctx != null && !ctx.isEmpty() && uri != null && uri.startsWith(ctx))
                ? uri.substring(ctx.length())
                : (uri == null ? "" : uri);
        if (path.startsWith("/auth/")
                || path.startsWith("/api/")
                || path.startsWith("/support/api/")
                || "/users/me".equals(path)
                || "/users/".equals(path)) {
            return true;
        }
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return true;
        }
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("application/json") && !accept.contains("text/html");
    }
}
