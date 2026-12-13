package io.github.herrcht.shared.web;

import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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
        if (isAdministrativePath(request.getRequestURI())) {
            log.warn("Security audit [ADMIN_OPERATION_FAILED]: actor={}, method={}, path={}, code={}",
                    resolveActorName(), request.getMethod(), request.getRequestURI(), ex.getErrorCode());
        }
        return buildProblemDetail(ex.getErrorCode(), ex.getMessage(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(AuthenticationException ex, HttpServletRequest request) {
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

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDeniedException(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Security audit [ACCESS_DENIED]: actor={}, method={}, path={}, remoteAddr={}",
                resolveActorName(), request.getMethod(), request.getRequestURI(), request.getRemoteAddr());
        return buildProblemDetail(ErrorCode.ACCESS_DENIED, ErrorCode.ACCESS_DENIED.getDefaultDetail(), request);
    }

    private String resolveActorName() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return (authentication != null && authentication.isAuthenticated())
                ? authentication.getName()
                : "anonymous";
    }

    private boolean isAdministrativePath(String path) {
        return path.startsWith("/api/iam/users") || path.startsWith("/api/iam/roles");
    }

    private ProblemDetail buildProblemDetail(ErrorCode errorCode, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.getDefaultStatus(), detail);
        problem.setType(URI.create(ERROR_TYPE_BASE + errorCode.slug()));
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", errorCode.name());
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}