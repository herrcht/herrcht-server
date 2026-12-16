package io.github.herrcht.iam.web;

import io.github.herrcht.iam.AuthenticatedUser;
import io.github.herrcht.iam.service.AccountEmailService;
import io.github.herrcht.iam.web.dto.*;
import io.github.herrcht.mail.MailTemplateService;
import io.github.herrcht.mail.RenderedMailTemplate;
import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.shared.exception.DomainException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AccountEmailController {

    private final AccountEmailService accountEmailService;
    private final MailTemplateService mailTemplateService;
    private final ServerProperties serverProperties;

    @PutMapping("/me/email")
    public ResponseEntity<EmailActionResponse> linkOrChangeEmail(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UpdateEmailRequest request
    ) {
        return ResponseEntity.ok(
                accountEmailService.requestEmailLinkOrChange(user.getId(), request.email(), request.currentPassword())
        );
    }

    @PostMapping("/me/email/resend")
    public ResponseEntity<EmailActionResponse> resendEmailVerification(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(accountEmailService.resendVerificationCode(user.getId()));
    }

    @PostMapping("/me/email/confirm")
    public ResponseEntity<UserProfileResponse> confirmEmailVerification(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ConfirmEmailRequest request
    ) {
        return ResponseEntity.ok(accountEmailService.confirmEmailVerification(user.getId(), request.code()));
    }

    @DeleteMapping("/me/email")
    public ResponseEntity<UserProfileResponse> unlinkEmail(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody(required = false) UnlinkEmailRequest request
    ) {
        String currentPassword = request != null ? request.currentPassword() : null;
        return ResponseEntity.ok(accountEmailService.unlinkEmail(user.getId(), currentPassword));
    }

    /**
     * Etapa 1 do link de reversão: renderiza o template externo/embutido {@code revert-email-confirm}
     * sem consumir o token (protege contra scanners de links de e-mail).
     */
    @GetMapping(value = "/email/revert", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> renderRevertConfirmationPage(
            @RequestParam(name = "token", required = false) String token,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        return accountEmailService.inspectRevertToken(token)
                .map(preview -> {
                    RenderedMailTemplate rendered = mailTemplateService.render(
                            "revert-email-confirm",
                            preview.preferredLanguage(),
                            Map.of(
                                    "serverName", serverProperties.getName(),
                                    "nickname", preview.nickname(),
                                    "currentEmail", preview.currentEmail(),
                                    "previousEmail", preview.previousEmail(),
                                    "token", token
                            )
                    );
                    return ResponseEntity.ok()
                            .contentType(MediaType.TEXT_HTML)
                            .body(rendered.htmlBody());
                })
                .orElseGet(() -> renderErrorPage(
                        HttpStatus.GONE,
                        extractPreferredLanguage(acceptLanguage),
                        "This revert link has already been used, expired, or is invalid."
                ));
    }

    /**
     * Etapa 2 do link de reversão: confirma a reversão após o clique no formulário HTML
     * e renderiza o template {@code revert-email-success}.
     */
    @PostMapping(
            value = "/email/revert",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE,
            produces = MediaType.TEXT_HTML_VALUE
    )
    public ResponseEntity<String> confirmRevertFromHtmlForm(
            @RequestParam("token") String token,
            @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage
    ) {
        try {
            AccountEmailService.RevertExecutionResult result = accountEmailService.executeEmailRevert(token);
            RenderedMailTemplate rendered = mailTemplateService.render(
                    "revert-email-success",
                    result.preferredLanguage(),
                    Map.of(
                            "serverName", serverProperties.getName(),
                            "nickname", result.nickname(),
                            "restoredEmail", result.restoredEmail()
                    )
            );
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(rendered.htmlBody());
        } catch (DomainException ex) {
            return renderErrorPage(
                    ex.getErrorCode().getDefaultStatus(),
                    extractPreferredLanguage(acceptLanguage),
                    ex.getMessage()
            );
        }
    }

    private ResponseEntity<String> renderErrorPage(HttpStatus status, String preferredLanguage, String errorMessage) {
        RenderedMailTemplate rendered = mailTemplateService.render(
                "revert-email-error",
                preferredLanguage,
                Map.of(
                        "serverName", serverProperties.getName(),
                        "errorMessage", errorMessage != null ? errorMessage : ""
                )
        );
        return ResponseEntity.status(status)
                .contentType(MediaType.TEXT_HTML)
                .body(rendered.htmlBody());
    }

    private static String extractPreferredLanguage(String acceptLanguageHeader) {
        if (acceptLanguageHeader == null || acceptLanguageHeader.isBlank()) {
            return null;
        }
        String first = acceptLanguageHeader.split(",")[0].trim();
        int semicolon = first.indexOf(';');
        return semicolon > 0 ? first.substring(0, semicolon).trim() : first;
    }
}