package io.github.herrcht.apps.shared.web;

import io.github.herrcht.apps.shared.exception.DomainException;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.security.AuthenticatedActor;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    private static final String ERROR_TYPE_BASE = "/errors/";

    @ExceptionHandler(DomainException.class)
    public ProblemDetail handleDomainException(DomainException ex, HttpServletRequest request) {
        String safePath = sanitizeForLog(request.getRequestURI());
        if (isAdministrativePath(safePath)) {
            log.warn("Security audit [ADMIN_OPERATION_FAILED]: actor={}, method={}, path={}, remoteAddr={}, code={}",
                    resolveActorIdentifier(), request.getMethod(), safePath, request.getRemoteAddr(), ex.getErrorCode());
        }
        return buildProblemDetail(ex.getErrorCode(), ex.getMessage(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex, HttpServletRequest request) {
        log.warn("Security audit [AUTHENTICATION_FAILED]: method={}, path={}, remoteAddr={}, reason={}",
                request.getMethod(), sanitizeForLog(request.getRequestURI()), request.getRemoteAddr(), ex.getClass().getSimpleName());
        return buildProblemDetail(ErrorCode.INVALID_CREDENTIALS, ErrorCode.INVALID_CREDENTIALS.getDefaultDetail(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        ProblemDetail problem = buildProblemDetail(ErrorCode.VALIDATION_ERROR, ErrorCode.VALIDATION_ERROR.getDefaultDetail(), request);

        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        err -> err.getDefaultMessage() != null ? err.getDefaultMessage() : "Invalid value",
                        (a, b) -> a
                ));
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgumentException(IllegalArgumentException ex, HttpServletRequest request) {
        String detail = (ex.getMessage() != null && !ex.getMessage().isBlank())
                ? ex.getMessage()
                : ErrorCode.VALIDATION_ERROR.getDefaultDetail();
        return buildProblemDetail(ErrorCode.VALIDATION_ERROR, detail, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDeniedException(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Security audit [ACCESS_DENIED]: actor={}, method={}, path={}, remoteAddr={}",
                resolveActorIdentifier(), request.getMethod(), sanitizeForLog(request.getRequestURI()), request.getRemoteAddr());
        return buildProblemDetail(ErrorCode.ACCESS_DENIED, ErrorCode.ACCESS_DENIED.getDefaultDetail(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResourceFound(NoResourceFoundException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "The requested resource was not found.");
        problem.setType(URI.create(ERROR_TYPE_BASE + "not-found"));
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", "RESOURCE_NOT_FOUND");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception [INTERNAL_ERROR]: actor={}, method={}, path={}, remoteAddr={}",
                resolveActorIdentifier(), request.getMethod(), sanitizeForLog(request.getRequestURI()), request.getRemoteAddr(), ex);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred."
        );
        problem.setType(URI.create(ERROR_TYPE_BASE + "internal-error"));
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", "INTERNAL_ERROR");
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    private String resolveActorIdentifier() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
            return "anonymous";
        }
        if (authentication.getPrincipal() instanceof AuthenticatedActor actor && actor.getId() != null) {
            return actor.getId().toString();
        }
        return sanitizeForLog(authentication.getName());
    }

    private boolean isAdministrativePath(String path) {
        return path.startsWith("/api/iam/users")
                || path.startsWith("/api/iam/roles")
                || path.startsWith("/api/moderation/staff/")
                || path.startsWith("/api/moderation/appeals")
                || path.startsWith("/api/messages/system/broadcast");
    }

    private ProblemDetail buildProblemDetail(ErrorCode errorCode, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.getDefaultStatus(), detail);
        problem.setType(URI.create(ERROR_TYPE_BASE + errorCode.slug()));
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", errorCode.name());
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}", " ");
    }
}