package io.github.herrcht.iam.service;

import io.github.herrcht.iam.SecurityActorResolver;
import io.github.herrcht.iam.domain.AccountSecurityToken;
import io.github.herrcht.iam.domain.TokenPurpose;
import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.*;
import io.github.herrcht.iam.repository.AccountSecurityTokenRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.web.dto.EmailActionResponse;
import io.github.herrcht.iam.web.dto.UserProfileResponse;
import io.github.herrcht.mail.EnqueueEmailCommand;
import io.github.herrcht.mail.MailDeliveryGateway;
import io.github.herrcht.mail.MailOutboxService;
import io.github.herrcht.shared.config.AccountTokensProperties;
import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.shared.exception.DomainException;
import io.github.herrcht.shared.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountEmailService {

    private final UserRepository userRepository;
    private final AccountSecurityTokenRepository tokenRepository;
    private final AccountSecurityTokenGenerator tokenGenerator;
    private final MailDeliveryGateway mailDeliveryGateway;
    private final MailOutboxService mailOutboxService;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final UserService userService;
    private final AccountTokensProperties accountTokensProperties;
    private final ServerProperties serverProperties;

    /**
     * Inicia o fluxo de verificação logo após o /register quando um e-mail opcional foi informado.
     * Se o provedor de e-mail estiver desabilitado no servidor, mantém o vínculo fraco sem falhar o cadastro.
     */
    @Transactional
    public void initiateInitialRegistrationVerification(User user) {
        if (user.getEmail() == null || user.getEmail().isBlank() || user.isEmailVerified()) {
            return;
        }
        if (!mailDeliveryGateway.isMailEnabled()) {
            log.debug("Skipping initial verification email for userId={} because mail delivery is disabled", user.getId());
            return;
        }
        issueAndEnqueueVerificationCode(user, user.getEmail(), null);
    }

    /**
     * Vincula ou altera o e-mail da conta:
     * - Se o usuário ainda NÃO tem e-mail verificado (vínculo fraco ou nulo): substitui imediatamente
     *   sem exigir senha e sem enviar alerta de reversão ao e-mail anterior.
     * - Se o usuário JÁ tem e-mail verificado (vínculo forte): exige senha atual, mantém o e-mail antigo
     *   ativo até que o código enviado ao novo endereço seja confirmado.
     */
    @Transactional
    public EmailActionResponse requestEmailLinkOrChange(UUID userId, String rawNewEmail, String currentPassword) {
        ensureMailEnabled();

        User user = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
        String normalizedNewEmail = normalizeEmail(rawNewEmail);

        if (user.isEmailVerified() && normalizedNewEmail.equalsIgnoreCase(user.getEmail())) {
            throw new EmailAlreadyInUseException();
        }

        // Unicidade Forte com Reivindicação (Claim) de vínculo fraco
        claimOrRejectConflictingEmail(user.getId(), normalizedNewEmail);

        if (user.isEmailVerified()) {
            // Vínculo forte existente: exige senha atual e mantém e-mail antigo até confirmar o novo
            if (currentPassword == null || currentPassword.isBlank()
                    || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
                throw new InvalidCredentialsException();
            }

            IssuedCode issued = issueAndEnqueueVerificationCode(user, normalizedNewEmail, user.getEmail());
            log.info("Iam audit [EMAIL_CHANGE_REQUESTED]: actor={}, userId={}, hasPreviousVerified=true",
                    SecurityActorResolver.currentActor(), user.getId());

            return new EmailActionResponse(
                    user.getEmail(),
                    true,
                    true,
                    issued.expiresAt(),
                    issued.resendAvailableAt()
            );
        } else {
            // Sem vínculo forte: atualiza imediatamente como vínculo fraco e envia código
            user.setEmail(normalizedNewEmail);
            user.setEmailVerified(false);
            user.setEmailVerifiedAt(null);
            userRepository.save(user);

            IssuedCode issued = issueAndEnqueueVerificationCode(user, normalizedNewEmail, null);
            log.info("Iam audit [EMAIL_LINK_REQUESTED]: actor={}, userId={}, hasPreviousVerified=false",
                    SecurityActorResolver.currentActor(), user.getId());

            return new EmailActionResponse(
                    normalizedNewEmail,
                    false,
                    true,
                    issued.expiresAt(),
                    issued.resendAvailableAt()
            );
        }
    }

    /**
     * Reenvia o código de verificação para o e-mail pendente da conta respeitando o cooldown configurado.
     */
    @Transactional
    public EmailActionResponse resendVerificationCode(UUID userId) {
        ensureMailEnabled();

        User user = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
        OffsetDateTime now = OffsetDateTime.now();

        AccountSecurityToken activeToken = tokenRepository
                .findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(user.getId(), TokenPurpose.EMAIL_VERIFICATION)
                .orElse(null);

        String targetEmail = null;
        String previousVerifiedEmail = null;

        if (activeToken != null && !activeToken.isExpired(now)) {
            int cooldownSec = accountTokensProperties.getVerificationResendCooldownSeconds();
            OffsetDateTime allowedAt = activeToken.getCreatedAt().plusSeconds(cooldownSec);
            if (now.isBefore(allowedAt)) {
                throw new ResendCooldownActiveException(
                        "You can request a new verification code after " + allowedAt + "."
                );
            }
            targetEmail = activeToken.getTargetEmail();
            previousVerifiedEmail = activeToken.getPreviousEmail();
        } else if (!user.isEmailVerified() && user.getEmail() != null && !user.getEmail().isBlank()) {
            // Caso o token anterior tenha expirado mas o usuário ainda tenha vínculo fraco pendente
            targetEmail = user.getEmail();
        } else {
            throw new NoPendingEmailVerificationException();
        }

        claimOrRejectConflictingEmail(user.getId(), targetEmail);
        IssuedCode issued = issueAndEnqueueVerificationCode(user, targetEmail, previousVerifiedEmail);

        log.info("Iam audit [EMAIL_VERIFICATION_RESENT]: actor={}, userId={}",
                SecurityActorResolver.currentActor(), user.getId());

        return new EmailActionResponse(
                user.getEmail(),
                user.isEmailVerified(),
                true,
                issued.expiresAt(),
                issued.resendAvailableAt()
        );
    }

    /**
     * Confirma o código de 6 dígitos recebido no novo e-mail.
     * Se havia um e-mail verificado anterior, envia alerta com link de reversão para o antigo endereço.
     */
    @Transactional(noRollbackFor = {
            InvalidSecurityTokenException.class,
            SecurityTokenExpiredException.class,
            SecurityTokenExhaustedException.class
    })
    public UserProfileResponse confirmEmailVerification(UUID userId, String rawCode) {
        User user = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
        OffsetDateTime now = OffsetDateTime.now();

        AccountSecurityToken token = tokenRepository
                .findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(user.getId(), TokenPurpose.EMAIL_VERIFICATION)
                .orElseThrow(NoPendingEmailVerificationException::new);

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

        String verifiedTargetEmail = normalizeEmail(token.getTargetEmail());
        String previousVerifiedEmail = token.getPreviousEmail();

        claimOrRejectConflictingEmail(user.getId(), verifiedTargetEmail);

        token.setConsumedAt(now);
        tokenRepository.save(token);
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.EMAIL_VERIFICATION, now);

        user.setEmail(verifiedTargetEmail);
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(now);
        User saved = userRepository.save(user);

        if (previousVerifiedEmail != null && !previousVerifiedEmail.isBlank()
                && !previousVerifiedEmail.equalsIgnoreCase(verifiedTargetEmail)
                && mailDeliveryGateway.isMailEnabled()) {
            issueAndEnqueueRevertNotice(saved, previousVerifiedEmail, verifiedTargetEmail, "email-changed-notice");
        }

        log.info("Iam audit [EMAIL_VERIFIED]: actor={}, userId={}, revertNoticeSent={}",
                SecurityActorResolver.currentActor(), saved.getId(), previousVerifiedEmail != null);

        return userService.getProfile(saved.getId());
    }

    /**
     * Desvincula o e-mail atual da conta:
     * - Vínculo fraco (emailVerified=false): remove imediatamente sem exigir senha e sem aviso.
     * - Vínculo forte (emailVerified=true): exige senha atual e dispara aviso com link de reversão
     *   para o e-mail antigo (impedindo bypass de revert via unlink + link).
     */
    @Transactional
    public UserProfileResponse unlinkEmail(UUID userId, String currentPassword) {
        User user = userRepository.findById(userId).orElseThrow(UserNotFoundException::new);
        OffsetDateTime now = OffsetDateTime.now();

        boolean hasEmail = user.getEmail() != null && !user.getEmail().isBlank();
        Optional<AccountSecurityToken> pendingVerification = tokenRepository
                .findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(user.getId(), TokenPurpose.EMAIL_VERIFICATION);

        if (!hasEmail && pendingVerification.isEmpty()) {
            throw new DomainException(ErrorCode.EMAIL_NOT_LINKED) {};
        }

        boolean wasVerified = user.isEmailVerified();
        String previousVerifiedEmail = user.getEmail();

        if (wasVerified) {
            if (currentPassword == null || currentPassword.isBlank()
                    || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
                throw new InvalidCredentialsException();
            }
        }

        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.EMAIL_VERIFICATION, now);
        user.setEmail(null);
        user.setEmailVerified(false);
        user.setEmailVerifiedAt(null);
        User saved = userRepository.save(user);

        if (wasVerified && previousVerifiedEmail != null && !previousVerifiedEmail.isBlank()
                && mailDeliveryGateway.isMailEnabled()) {
            issueAndEnqueueRevertNotice(saved, previousVerifiedEmail, null, "email-unlinked-notice");
        }

        log.info("Iam audit [EMAIL_UNLINKED]: actor={}, userId={}, revertNoticeSent={}",
                SecurityActorResolver.currentActor(), saved.getId(), wasVerified && mailDeliveryGateway.isMailEnabled());

        return userService.getProfile(saved.getId());
    }

    /**
     * Consulta dados de visualização para renderizar a página HTML de confirmação de reversão
     * sem consumir o token (impede que scanners de link de e-mail consumam o token antes do usuário).
     */
    @Transactional(readOnly = true)
    public Optional<RevertPreviewData> inspectRevertToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        String hash = tokenGenerator.sha256Hex(rawToken);
        OffsetDateTime now = OffsetDateTime.now();

        return tokenRepository
                .findFirstByPurposeAndTokenHashAndConsumedAtIsNullOrderByCreatedAtDesc(TokenPurpose.EMAIL_CHANGE_REVERT, hash)
                .filter(token -> token.isUsable(now))
                .flatMap(token -> userRepository.findById(token.getUserId())
                        .map(user -> new RevertPreviewData(
                                user.getNickname(),
                                user.getPreferredLanguage(),
                                token.getPreviousEmail(),
                                token.getTargetEmail()
                        )));
    }

    /**
     * Executa efetivamente a reversão do e-mail após o usuário clicar em Confirmar na página web.
     */
    @Transactional
    public RevertExecutionResult executeEmailRevert(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidSecurityTokenException("Missing revert token.");
        }
        String hash = tokenGenerator.sha256Hex(rawToken);
        OffsetDateTime now = OffsetDateTime.now();

        AccountSecurityToken token = tokenRepository
                .findFirstByPurposeAndTokenHashAndConsumedAtIsNullOrderByCreatedAtDesc(TokenPurpose.EMAIL_CHANGE_REVERT, hash)
                .orElseThrow(() -> new InvalidSecurityTokenException("Invalid or already used revert link."));

        if (token.isExpired(now)) {
            throw new SecurityTokenExpiredException();
        }

        User user = userRepository.findById(token.getUserId()).orElseThrow(UserNotFoundException::new);
        String restoredEmail = normalizeEmail(token.getPreviousEmail());

        // Garante que o e-mail antigo não foi ocupado por outra conta verificada nesse meio tempo
        claimOrRejectConflictingEmail(user.getId(), restoredEmail);

        token.setConsumedAt(now);
        tokenRepository.save(token);
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.EMAIL_VERIFICATION, now);
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.EMAIL_CHANGE_REVERT, now);

        user.setEmail(restoredEmail);
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(now);
        userRepository.save(user);

        // Derruba todas as sessões ativas para neutralizar eventual invasor
        sessionService.revokeAllByUserId(user.getId(), "EMAIL_CHANGE_REVERTED");

        log.warn("Security event [EMAIL_CHANGE_REVERTED]: userId={}, restoredEmail={}",
                user.getId(), restoredEmail);

        return new RevertExecutionResult(user.getNickname(), user.getPreferredLanguage(), restoredEmail);
    }

    private void claimOrRejectConflictingEmail(UUID currentUserId, String normalizedEmail) {
        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(other -> {
            if (other.getId().equals(currentUserId)) {
                return;
            }
            if (other.isEmailVerified()) {
                throw new EmailAlreadyInUseException();
            }
            // Vínculo fraco em outra conta: desvincula e invalida tokens pendentes da outra conta
            OffsetDateTime now = OffsetDateTime.now();
            tokenRepository.invalidateAllActiveForUserAndPurpose(other.getId(), TokenPurpose.EMAIL_VERIFICATION, now);
            other.setEmail(null);
            other.setEmailVerified(false);
            other.setEmailVerifiedAt(null);
            userRepository.saveAndFlush(other);
            log.info("Security event [UNVERIFIED_EMAIL_CLAIMED]: releasedFromUserId={}, claimedByUserId={}",
                    other.getId(), currentUserId);
        });
    }

    private IssuedCode issueAndEnqueueVerificationCode(User user, String targetEmail, String previousVerifiedEmail) {
        OffsetDateTime now = OffsetDateTime.now();
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.EMAIL_VERIFICATION, now);

        String rawCode = tokenGenerator.generateNumericCode();
        int ttlMinutes = accountTokensProperties.getVerificationCodeTtlMinutes();
        int cooldownSeconds = accountTokensProperties.getVerificationResendCooldownSeconds();
        int maxAttempts = accountTokensProperties.getMaxCodeAttempts();

        OffsetDateTime expiresAt = now.plusMinutes(ttlMinutes);
        AccountSecurityToken token = AccountSecurityToken.builder()
                .userId(user.getId())
                .purpose(TokenPurpose.EMAIL_VERIFICATION)
                .tokenHash(tokenGenerator.sha256Hex(rawCode))
                .targetEmail(targetEmail)
                .previousEmail(previousVerifiedEmail)
                .attempts(0)
                .maxAttempts(maxAttempts)
                .expiresAt(expiresAt)
                .build();
        AccountSecurityToken saved = tokenRepository.save(token);

        mailOutboxService.enqueue(EnqueueEmailCommand.of(
                targetEmail,
                "verify-email",
                user.getPreferredLanguage(),
                "email-verification",
                "email-verify:" + saved.getId(),
                Map.of(
                        "serverName", serverProperties.getName(),
                        "nickname", user.getNickname(),
                        "code", rawCode,
                        "expiresInMinutes", ttlMinutes
                )
        ));

        return new IssuedCode(expiresAt, now.plusSeconds(cooldownSeconds));
    }

    private void issueAndEnqueueRevertNotice(User user, String previousEmail, String newEmail, String templateKey) {
        OffsetDateTime now = OffsetDateTime.now();
        tokenRepository.invalidateAllActiveForUserAndPurpose(user.getId(), TokenPurpose.EMAIL_CHANGE_REVERT, now);

        String rawToken = tokenGenerator.generateOpaqueToken();
        int ttlHours = accountTokensProperties.getRevertTokenTtlHours();

        AccountSecurityToken revertToken = AccountSecurityToken.builder()
                .userId(user.getId())
                .purpose(TokenPurpose.EMAIL_CHANGE_REVERT)
                .tokenHash(tokenGenerator.sha256Hex(rawToken))
                .targetEmail(newEmail)
                .previousEmail(previousEmail)
                .attempts(0)
                .maxAttempts(1)
                .expiresAt(now.plusHours(ttlHours))
                .build();
        AccountSecurityToken saved = tokenRepository.save(revertToken);

        String baseUrl = accountTokensProperties.getPublicBaseUrl().replaceAll("/+$", "");
        String revertUrl = baseUrl + "/api/auth/email/revert?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);

        Map<String, Object> variables = new HashMap<>();
        variables.put("serverName", serverProperties.getName());
        variables.put("nickname", user.getNickname());
        variables.put("newEmail", newEmail != null ? newEmail : "(unlinked)");
        variables.put("revertUrl", revertUrl);
        variables.put("revertToken", rawToken);
        variables.put("expiresInHours", ttlHours);

        mailOutboxService.enqueue(EnqueueEmailCommand.of(
                previousEmail,
                templateKey,
                user.getPreferredLanguage(),
                "security-alert",
                "email-revert:" + saved.getId(),
                variables
        ));
    }

    private void ensureMailEnabled() {
        if (!mailDeliveryGateway.isMailEnabled()) {
            throw new MailDeliveryDisabledException();
        }
    }

    private static String normalizeEmail(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    private record IssuedCode(OffsetDateTime expiresAt, OffsetDateTime resendAvailableAt) {
    }

    public record RevertPreviewData(
            String nickname,
            String preferredLanguage,
            String previousEmail,
            String currentEmail
    ) {
    }

    public record RevertExecutionResult(
            String nickname,
            String preferredLanguage,
            String restoredEmail
    ) {
    }
}