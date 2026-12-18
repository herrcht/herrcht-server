package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.SecurityActorResolver;
import io.github.herrcht.apps.iam.domain.AccountSecurityToken;
import io.github.herrcht.apps.iam.domain.TokenPurpose;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.exception.*;
import io.github.herrcht.apps.iam.repository.AccountSecurityTokenRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.PasswordCodeResponse;
import io.github.herrcht.apps.mail.EnqueueEmailCommand;
import io.github.herrcht.apps.mail.MailDeliveryGateway;
import io.github.herrcht.apps.mail.MailOutboxService;
import io.github.herrcht.apps.shared.config.AccountTokensProperties;
import io.github.herrcht.apps.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountPasswordService {

    private final UserRepository userRepository;
    private final AccountSecurityTokenRepository tokenRepository;
    private final AccountSecurityTokenGenerator tokenGenerator;
    private final MailDeliveryGateway mailDeliveryGateway;
    private final MailOutboxService mailOutboxService;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final ServerProperties serverProperties;
    private final AccountTokensProperties  accountTokensProperties;

    /**
     * Solicita o código de confirmação enviado ao e-mail verificado do usuário antes de alterar a senha.
     */
    @Transactional
    public PasswordCodeResponse requestAuthenticatedPasswordChangeCode(UUID userId) {
        if (!mailDeliveryGateway.isMailEnabled()) {
            throw new MailDeliveryDisabledException();
        }

        User user = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
        if (!user.isEmailVerified() || user.getEmail() == null || user.getEmail().isBlank()) {
            throw new VerifiedEmailRequiredException();
        }

        OffsetDateTime now = OffsetDateTime.now();
        int cooldownSeconds = accountTokensProperties.getPasswordResendCooldownSeconds();

        Optional<AccountSecurityToken> active = tokenRepository
                .findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                        user.getId(),
                        TokenPurpose.PASSWORD_CHANGE_CONFIRM
                );

        if (active.isPresent() && !active.get().isExpired(now)) {
            OffsetDateTime allowedAt = active.get().getCreatedAt().plusSeconds(cooldownSeconds);
            if (now.isBefore(allowedAt)) {
                throw new ResendCooldownActiveException(
                        "You can request a new password verification code after " + allowedAt + "."
                );
            }
        }

        IssuedCode issued = issueAndEnqueueCode(
                user,
                TokenPurpose.PASSWORD_CHANGE_CONFIRM,
                "password-change-code",
                "password-change",
                "pwd-change:"
        );

        log.info("Iam audit [PASSWORD_CHANGE_CODE_SENT]: actor={}, userId={}",
                SecurityActorResolver.currentActor(), user.getId());

        return new PasswordCodeResponse(true, issued.expiresAt(), issued.resendAvailableAt());
    }

    /**
     * Altera a senha do usuário autenticado:
     * - Se o e-mail estiver verificado (vínculo forte) e o provedor de e-mail estiver ativo:
     *   exige {@code currentPassword} + {@code verificationCode} válido.
     * - Caso contrário (sem e-mail ou vínculo fraco não verificado):
     *   exige apenas {@code currentPassword}.
     */
    @Transactional(noRollbackFor = {
            InvalidSecurityTokenException.class,
            SecurityTokenExpiredException.class,
            SecurityTokenExhaustedException.class
    })
    public void changeAuthenticatedPassword(
            UUID userId,
            String currentPassword,
            String newPassword,
            String verificationCode
    ) {
        User user = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);

        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new PasswordUnchangedException();
        }

        OffsetDateTime now = OffsetDateTime.now();
        boolean requiresEmailCode = user.isEmailVerified()
                && user.getEmail() != null
                && !user.getEmail().isBlank()
                && mailDeliveryGateway.isMailEnabled();

        if (requiresEmailCode) {
            if (verificationCode == null || verificationCode.isBlank()) {
                throw new PasswordVerificationCodeRequiredException();
            }
            validateAndConsumeCode(user.getId(), TokenPurpose.PASSWORD_CHANGE_CONFIRM, verificationCode, now);
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.PASSWORD_CHANGE_CONFIRM, now);
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.PASSWORD_RESET, now);
        sessionService.revokeAllByUserId(user.getId(), "PASSWORD_CHANGED");

        log.info("Security event [PASSWORD_CHANGED]: actor={}, userId={}, verifiedEmailConfirmed={}",
                SecurityActorResolver.currentActor(), user.getId(), requiresEmailCode);
    }

    /**
     * Inicia o fluxo "Esqueci minha senha" de forma silenciosa e resistente à enumeração de contas.
     * Sempre conclui normalmente mesmo se o e-mail não existir ou não estiver verificado.
     */
    @Transactional
    public void requestForgotPasswordCode(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank() || !mailDeliveryGateway.isMailEnabled()) {
            return;
        }

        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (userOpt.isEmpty()) {
            return;
        }

        User user = userOpt.get();
        // Vínculo fraco (não verificado) não permite recuperação de senha
        if (!user.isEmailVerified()) {
            log.debug("Ignoring forgot-password request for unverified email userId={}", user.getId());
            return;
        }

        OffsetDateTime now = OffsetDateTime.now();
        int cooldownSeconds = accountTokensProperties.getPasswordResendCooldownSeconds();

        Optional<AccountSecurityToken> active = tokenRepository
                .findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
                        user.getId(),
                        TokenPurpose.PASSWORD_RESET
                );

        if (active.isPresent() && !active.get().isExpired(now)) {
            OffsetDateTime allowedAt = active.get().getCreatedAt().plusSeconds(cooldownSeconds);
            if (now.isBefore(allowedAt)) {
                log.debug("Suppressing forgot-password email due to active cooldown for userId={}", user.getId());
                return;
            }
        }

        issueAndEnqueueCode(
                user,
                TokenPurpose.PASSWORD_RESET,
                "password-reset",
                "password-reset",
                "pwd-reset:"
        );

        log.info("Security event [PASSWORD_RESET_REQUESTED]: userId={}", user.getId());
    }

    /**
     * Conclui a redefinição de senha via código recebido no e-mail verificado.
     */
    @Transactional(noRollbackFor = {
            InvalidSecurityTokenException.class,
            SecurityTokenExpiredException.class,
            SecurityTokenExhaustedException.class
    })
    public void resetPasswordWithCode(String rawEmail, String rawCode, String newPassword) {
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(User::isEmailVerified)
                .orElseThrow(InvalidSecurityTokenException::new);

        OffsetDateTime now = OffsetDateTime.now();
        validateAndConsumeCode(user.getId(), TokenPurpose.PASSWORD_RESET, rawCode, now);

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.PASSWORD_RESET, now);
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.PASSWORD_CHANGE_CONFIRM, now);
        sessionService.revokeAllByUserId(user.getId(), "PASSWORD_RESET");

        log.info("Security event [PASSWORD_RESET_COMPLETED]: userId={}", user.getId());
    }

    private void validateAndConsumeCode(UUID userId, TokenPurpose purpose, String rawCode, OffsetDateTime now) {
        AccountSecurityToken token = tokenRepository
                .findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(userId, purpose)
                .orElseThrow(InvalidSecurityTokenException::new);

        if (token.isExpired(now)) {
            throw new SecurityTokenExpiredException();
        }
        if (token.isExhausted()) {
            throw new SecurityTokenExhaustedException();
        }

        if (!tokenGenerator.matches(rawCode, token.getTokenHash())) {
            token.setAttempts(token.getAttempts() + 1);
            if (token.isExhausted()) {
                token.setConsumedAt(now);
            }
            tokenRepository.save(token);
            throw new InvalidSecurityTokenException();
        }

        token.setConsumedAt(now);
        tokenRepository.save(token);
    }

    private IssuedCode issueAndEnqueueCode(
            User user,
            TokenPurpose purpose,
            String templateKey,
            String category,
            String idempotencyPrefix
    ) {
        OffsetDateTime now = OffsetDateTime.now();
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), purpose, now);

        String rawCode = tokenGenerator.generateNumericCode();
        int ttlMinutes = accountTokensProperties.getPasswordCodeTtlMinutes();
        int cooldownSeconds = accountTokensProperties.getPasswordResendCooldownSeconds();
        int maxAttempts = accountTokensProperties.getMaxCodeAttempts();

        OffsetDateTime expiresAt = now.plusMinutes(ttlMinutes);
        AccountSecurityToken token = AccountSecurityToken.builder()
                .userId(user.getId())
                .purpose(purpose)
                .tokenHash(tokenGenerator.sha256Hex(rawCode))
                .targetEmail(user.getEmail())
                .attempts(0)
                .maxAttempts(maxAttempts)
                .expiresAt(expiresAt)
                .build();
        AccountSecurityToken saved = tokenRepository.save(token);

        mailOutboxService.enqueue(EnqueueEmailCommand.of(
                user.getEmail(),
                templateKey,
                user.getPreferredLanguage(),
                category,
                idempotencyPrefix + saved.getId(),
                Map.of(
                        "serverName", serverProperties.getName(),
                        "nickname", user.getNickname(),
                        "code", rawCode,
                        "expiresInMinutes", ttlMinutes
                )
        ));

        return new IssuedCode(expiresAt, now.plusSeconds(cooldownSeconds));
    }

    private record IssuedCode(OffsetDateTime expiresAt, OffsetDateTime resendAvailableAt) {
    }
}