package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.exception.AccountBannedException;
import io.github.herrcht.apps.iam.exception.InvalidCredentialsException;
import io.github.herrcht.apps.iam.service.AuthService;
import io.github.herrcht.apps.iam.service.SessionService;
import io.github.herrcht.apps.iam.service.UserService;
import io.github.herrcht.apps.iam.web.dto.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final SessionService sessionService;

    @PostMapping("/register")
    public ResponseEntity<AuthUserResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        String clientIp = httpRequest.getRemoteAddr();
        String emailHash = hashIdentifier(request.email());
        try {
            AuthUserResponse response = authService.register(request);
            log.info("Security event [ACCOUNT_CREATED]: userId={}, nickname=\"{}\", emailHash={}, ip={}",
                    response.id(), sanitizeForLog(response.nickname()), emailHash, clientIp);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (RuntimeException ex) {
            log.warn("Security event [ACCOUNT_CREATION_FAILED]: nickname=\"{}\", emailHash={}, ip={}, reason={}",
                    sanitizeForLog(request.nickname()), emailHash, clientIp, ex.getClass().getSimpleName());
            throw ex;
        }
    }

    @PostMapping("/login")
    public ResponseEntity<AuthUserResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String clientIp = httpRequest.getRemoteAddr();
        String safeNickname = sanitizeForLog(request.nickname());
        try {
            AuthUserResponse response = authService.login(request, httpRequest, httpResponse);
            log.info("Security event [LOGIN_SUCCESS]: userId={}, nickname=\"{}\", ip={}",
                    response.id(), sanitizeForLog(response.nickname()), clientIp);
            return ResponseEntity.ok(response);
        } catch (InvalidCredentialsException ex) {
            log.warn("Security event [LOGIN_FAILED]: nickname=\"{}\", ip={}", safeNickname, clientIp);
            throw ex;
        } catch (AccountBannedException ex) {
            log.warn("Security event [LOGIN_BLOCKED]: nickname=\"{}\", ip={}, code={}",
                    safeNickname, clientIp, ex.getErrorCode().name());
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest request
    ) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        if (user != null) {
            log.info("Security event [LOGOUT]: userId={}, ip={}", user.getId(), request.getRemoteAddr());
        }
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

    @PatchMapping("/me/language")
    public ResponseEntity<UserProfileResponse> changePreferredLanguage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChangeLanguageRequest request
    ) {
        return ResponseEntity.ok(
                userService.changePreferredLanguage(user.getId(), request.preferredLanguage())
        );
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<SessionResponse>> listOwnSessions(
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest request
    ) {
        HttpSession currentSession = request.getSession(false);
        String currentSessionId = currentSession != null ? currentSession.getId() : null;

        List<SessionResponse> sessions = sessionService.listOwnSessions(user.getId(), currentSessionId)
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
        sessionService.revokeOwnSession(user.getId(), sessionId);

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

        int revoked = sessionService.revokeAllOtherOwnSessions(user.getId(), currentSessionId);
        return ResponseEntity.ok(new RevokedSessionsResponse(revoked));
    }

    @GetMapping("/me/nickname-history")
    public ResponseEntity<List<NicknameHistoryResponse>> getOwnNicknameHistory(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(userService.getNicknameHistory(user.getId()));
    }

    private static String hashIdentifier(String raw) {
        if (raw == null || raw.isBlank()) {
            return "none";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 6);
        } catch (NoSuchAlgorithmException ex) {
            return Integer.toHexString(raw.trim().toLowerCase().hashCode());
        }
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n\\t]", " ");
    }
}