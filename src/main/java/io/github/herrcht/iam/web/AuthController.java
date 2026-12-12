package io.github.herrcht.iam.web;

import io.github.herrcht.iam.AuthenticatedUser;
import io.github.herrcht.iam.exception.AccountBannedException;
import io.github.herrcht.iam.exception.InvalidCredentialsException;
import io.github.herrcht.iam.service.AuthService;
import io.github.herrcht.iam.service.SessionService;
import io.github.herrcht.iam.service.UserService;
import io.github.herrcht.iam.web.dto.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final SessionService sessionService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;

    @PostMapping("/register")
    public ResponseEntity<AuthUserResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        String clientIp = resolveClientIp(httpRequest);
        String normalizedEmail = request.email().trim().toLowerCase();
        try {
            AuthUserResponse response = authService.register(request);
            log.info("Security event [ACCOUNT_CREATED]: userId={}, nickname={}, email={}, ip={}",
                    response.id(), response.nickname(), response.email(), clientIp);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (RuntimeException ex) {
            log.warn("Security event [ACCOUNT_CREATION_FAILED]: email={}, ip={}, reason={}",
                    normalizedEmail, clientIp, ex.getClass().getSimpleName());
            throw ex;
        }
    }

    @PostMapping("/login")
    public ResponseEntity<AuthUserResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String clientIp = resolveClientIp(httpRequest);
        String normalizedEmail = request.email().trim().toLowerCase();
        try {
            AuthUserResponse response = authService.login(request, httpRequest, httpResponse);
            log.info("Security event [LOGIN_SUCCESS]: userId={}, email={}, ip={}",
                    response.id(), response.email(), clientIp);
            return ResponseEntity.ok(response);
        } catch (InvalidCredentialsException ex) {
            log.warn("Security event [LOGIN_FAILED]: email={}, ip={}", normalizedEmail, clientIp);
            throw ex;
        } catch (AccountBannedException ex) {
            log.warn("Security event [LOGIN_BLOCKED]: email={}, ip={}, code={}",
                    normalizedEmail, clientIp, ex.getErrorCode().name());
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(userService.getProfile(principal.getId()));
    }

    @PatchMapping("/me/nickname")
    public ResponseEntity<UserProfileResponse> changeNickname(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChangeNickname request
    ) {
        return ResponseEntity.ok(userService.changeNickname(user.getId(), request));
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<SessionResponse>> listOwnSessions(
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest request
    ) {
        HttpSession currentSession = request.getSession(false);
        String currentSessionId = currentSession != null ? currentSession.getId() : null;

        List<SessionResponse> sessions = sessionService.listOwnSessions(user.getEmail(), currentSessionId)
                .stream()
                .map(SessionResponse::from)
                .toList();
        return ResponseEntity.ok(sessions);
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> revokeOwnSession(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable String sessionId,
            HttpServletRequest request
    ) {
        sessionService.revokeOwnSession(user.getEmail(), sessionId);

        HttpSession currentSession = request.getSession(false);
        if (currentSession != null && currentSession.getId().equals(sessionId)) {
            SecurityContextHolder.clearContext();
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/sessions")
    public ResponseEntity<RevokedSessionsResponse> revokeAllOtherOwnSessions(
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest request
    ) {
        HttpSession currentSession = request.getSession(false);
        String currentSessionId = currentSession != null ? currentSession.getId() : null;

        int revoked = sessionService.revokeAllOtherOwnSessions(user.getEmail(), currentSessionId);
        return ResponseEntity.ok(new RevokedSessionsResponse(revoked));
    }

    @GetMapping("/me/nickname-history")
    public ResponseEntity<List<NicknameHistoryResponse>> getOwnNicknameHistory(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(userService.getNicknameHistory(user.getId()));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}