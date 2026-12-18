package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.service.AccountPasswordService;
import io.github.herrcht.apps.iam.web.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AccountPasswordController {

    private final AccountPasswordService accountPasswordService;

    @PostMapping("/me/password/request-code")
    public ResponseEntity<PasswordCodeResponse> requestPasswordChangeCode(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(
                accountPasswordService.requestAuthenticatedPasswordChangeCode(user.getId())
        );
    }

    @PutMapping("/me/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        accountPasswordService.changeAuthenticatedPassword(
                user.getId(),
                request.currentPassword(),
                request.newPassword(),
                request.verificationCode()
        );
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password/forgot")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request
    ) {
        accountPasswordService.requestForgotPasswordCode(request.email());
        return ResponseEntity.ok(ForgotPasswordResponse.standard());
    }

    @PostMapping("/password/reset")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request
    ) {
        accountPasswordService.resetPasswordWithCode(
                request.email(),
                request.code(),
                request.newPassword()
        );
        return ResponseEntity.noContent().build();
    }
}