package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.domain.TokenPurpose;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.exception.*;
import io.github.herrcht.apps.iam.repository.AccountSecurityTokenRepository;
import io.github.herrcht.apps.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.AuthUserResponse;
import io.github.herrcht.apps.iam.web.dto.LoginRequest;
import io.github.herrcht.apps.iam.web.dto.RegisterRequest;
import io.github.herrcht.apps.moderation.ModerationEnforcementPort;
import io.github.herrcht.apps.shared.config.ServerProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final ServerProperties serverProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final ModerationEnforcementPort moderationEnforcementPort;
    private final UserNicknameHistoryRepository nicknameHistoryRepository;
    private final AccountSecurityTokenRepository tokenRepository;
    private final AccountEmailService accountEmailService;

    @Transactional
    public AuthUserResponse register(RegisterRequest request) {
        if (!serverProperties.isRegistrationEnabled()) {
            throw new RegistrationDisabledException();
        }
        String normalizedNickname = request.nickname().trim();
        String normalizedEmail = normalizeOptionalEmail(request.email());

        if (normalizedEmail != null) {
            userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(existing -> {
                if (existing.isEmailVerified()) {
                    throw new EmailAlreadyInUseException();
                }
                // Vínculo fraco em outra conta: libera para o novo cadastro
                tokenRepository.invalidateAllActiveForUserAndPurpose(
                        existing.getId(),
                        TokenPurpose.EMAIL_VERIFICATION,
                        OffsetDateTime.now()
                );
                existing.setEmail(null);
                existing.setEmailVerified(false);
                existing.setEmailVerifiedAt(null);
                userRepository.saveAndFlush(existing);
            });
        }

        if (userRepository.existsByNicknameIgnoreCase(normalizedNickname)) {
            throw new NicknameAlreadyInUseException();
        }

        if (nicknameHistoryRepository.existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(
                normalizedNickname, OffsetDateTime.now())) {
            throw new NicknameInQuarantineException(
                    "The nickname '" + normalizedNickname + "' is in a 90-day quarantine period."
            );
        }

        User user = User.builder()
                .nickname(normalizedNickname)
                .email(normalizedEmail)
                .emailVerified(false)
                .preferredLanguage(canonicalLanguageOrNull(request.preferredLanguage()))
                .passwordHash(passwordEncoder.encode(request.password()))
                .build();

        User saved = userRepository.save(user);
        accountEmailService.initiateInitialRegistrationVerification(saved);
        return new AuthUserResponse(saved.getId(), saved.getNickname(), saved.getEmail(), saved.isEmailVerified(), saved.getPreferredLanguage());
    }

    public AuthUserResponse login(
            LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String normalizedNickname = request.nickname().trim();
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedNickname, request.password())
            );
        } catch (AuthenticationException ex) {
            throw new InvalidCredentialsException();
        }

        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();

        moderationEnforcementPort.findActiveBan(principal.getId()).ifPresent(ban -> {
            throw new AccountBannedException(
                    "Your account is suspended (" + ban.type() + "). Reason: " + ban.reason()
            );
        });

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        return new AuthUserResponse(
                principal.getId(),
                principal.getNickname(),
                principal.getEmail(),
                principal.isEmailVerified(),
                principal.getPreferredLanguage()
        );
    }

    private static String normalizeOptionalEmail(String rawEmail) {
        if (rawEmail == null) {
            return null;
        }
        String trimmed = rawEmail.trim().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String canonicalLanguageOrNull(String rawLanguage) {
        if (rawLanguage == null || rawLanguage.isBlank()) {
            return null;
        }
        return Locale.forLanguageTag(rawLanguage.trim()).toLanguageTag();
    }
}