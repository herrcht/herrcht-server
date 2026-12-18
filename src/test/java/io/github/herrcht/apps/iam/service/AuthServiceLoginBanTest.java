package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.exception.AccountBannedException;
import io.github.herrcht.apps.iam.repository.AccountSecurityTokenRepository;
import io.github.herrcht.apps.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.LoginRequest;
import io.github.herrcht.apps.moderation.ModerationEnforcementPort;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceLoginBanTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private SecurityContextRepository securityContextRepository;

    @Mock
    private ModerationEnforcementPort moderationEnforcementPort;

    @Mock
    private HttpServletRequest httpRequest;

    @Mock
    private HttpServletResponse httpResponse;

    private AuthService authService;

    private UserNicknameHistoryRepository userNicknameHistoryRepository;

    private AccountSecurityTokenRepository accountSecurityTokenRepository;

    private AccountEmailService accountEmailService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                new ServerProperties(),
                userRepository,
                passwordEncoder,
                authenticationManager,
                securityContextRepository,
                moderationEnforcementPort,
                userNicknameHistoryRepository,
                accountSecurityTokenRepository,
                accountEmailService
        );
    }

    @Test
    @DisplayName("Should throw AccountBannedException when user has an active ban")
    void shouldRejectBannedUserLogin() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .id(userId)
                .nickname("BannedPilot")
                .email("banned@herrcht.test")
                .passwordHash("encoded")
                .build();

        AuthenticatedUser principal = new AuthenticatedUser(user);
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(moderationEnforcementPort.findActiveBan(userId)).thenReturn(Optional.of(
                new ModerationEnforcementPort.ActiveRestriction(
                        UUID.randomUUID(),
                        "PERMANENT_BAN",
                        "Severe exploit",
                        null
                )
        ));

        AccountBannedException ex = assertThrows(
                AccountBannedException.class,
                () -> authService.login(new LoginRequest("banned@herrcht.test", "Pass123!"), httpRequest, httpResponse)
        );

        assertEquals(ErrorCode.ACCOUNT_BANNED, ex.getErrorCode());
        verify(securityContextRepository, never()).saveContext(any(), any(), any());
    }
}