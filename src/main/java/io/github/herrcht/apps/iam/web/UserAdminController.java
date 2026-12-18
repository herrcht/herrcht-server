package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.service.SessionService;
import io.github.herrcht.apps.iam.service.UserService;
import io.github.herrcht.apps.iam.web.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/iam/users")
@RequiredArgsConstructor
public class UserAdminController {

    private final UserService userService;
    private final SessionService sessionService;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_VIEW_DETAILS')")
    public ResponseEntity<Page<UserProfileResponse>> listOrSearchUsers(
            @RequestParam(name = "query", required = false) String query,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(userService.listUsers(query, pageable));
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('USER_VIEW_DETAILS')")
    public ResponseEntity<UserProfileResponse> getUser(@PathVariable UUID userId) {
        return ResponseEntity.ok(userService.getUser(userId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('USER_CREATE')")
    public ResponseEntity<UserProfileResponse> createUser(@Valid @RequestBody AdminCreateUserRequest request) {
        UserProfileResponse created = userService.createUser(
                request.nickname(),
                request.email(),
                request.password(),
                request.roleId(),
                request.preferredLanguage()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{userId}/role")
    @PreAuthorize("hasAuthority('USER_ASSIGN_ROLE')")
    public ResponseEntity<UserProfileResponse> assignRole(
            @PathVariable UUID userId,
            @Valid @RequestBody AssignUserRoleRequest request
    ) {
        return ResponseEntity.ok(userService.assignRole(userId, request.roleId()));
    }

    @PatchMapping("/{userId}/nickname")
    @PreAuthorize("hasAuthority('USER_RENAME_OVERRIDE')")
    public ResponseEntity<UserProfileResponse> adminChangeNickname(
            @PathVariable UUID userId,
            @Valid @RequestBody ChangeNickname request
    ) {
        return ResponseEntity.ok(userService.adminChangeNickname(userId, request.nickname()));
    }

    @PostMapping("/{userId}/reset-password")
    @PreAuthorize("hasAuthority('USER_PASSWORD_RESET')")
    public ResponseEntity<Void> adminResetPassword(
            @PathVariable UUID userId,
            @Valid @RequestBody AdminResetPasswordRequest request
    ) {
        userService.adminResetPassword(userId, request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("hasAuthority('USER_DELETE')")
    public ResponseEntity<Void> deleteUser(@PathVariable UUID userId) {
        userService.deleteUser(userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{userId}/sessions")
    @PreAuthorize("hasAuthority('USER_VIEW_SESSIONS')")
    public ResponseEntity<List<SessionResponse>> listUserSessions(@PathVariable UUID userId) {
        List<SessionResponse> sessions = sessionService.listUserSessions(userId).stream()
                .map(SessionResponse::from)
                .toList();
        return ResponseEntity.ok(sessions);
    }

    @DeleteMapping("/{userId}/sessions")
    @PreAuthorize("hasAuthority('USER_REVOKE_SESSIONS')")
    public ResponseEntity<RevokedSessionsResponse> revokeAllUserSessions(@PathVariable UUID userId) {
        int revoked = sessionService.revokeAllUserSessions(userId);
        return ResponseEntity.ok(new RevokedSessionsResponse(revoked));
    }

    @GetMapping("/{userId}/nickname-history")
    @PreAuthorize("hasAuthority('USER_VIEW_DETAILS')")
    public ResponseEntity<List<NicknameHistoryResponse>> getUserNicknameHistory(@PathVariable UUID userId) {
        return ResponseEntity.ok(userService.getNicknameHistory(userId));
    }

    @PatchMapping("/{userId}/language")
    @PreAuthorize("hasAuthority('USER_EDIT_LANGUAGE')")
    public ResponseEntity<UserProfileResponse> adminChangePreferredLanguage(
            @PathVariable UUID userId,
            @Valid @RequestBody ChangeLanguageRequest request
    ) {
        return ResponseEntity.ok(
                userService.changePreferredLanguage(userId, request.preferredLanguage())
        );
    }
}