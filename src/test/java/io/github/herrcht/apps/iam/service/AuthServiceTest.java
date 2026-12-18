package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.domain.TokenPurpose;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.exception.EmailAlreadyInUseException;
import io.github.herrcht.apps.iam.exception.NicknameAlreadyInUseException;
import io.github.herrcht.apps.iam.exception.RegistrationDisabledException;
import io.github.herrcht.apps.iam.repository.AccountSecurityTokenRepository;
import io.github.herrcht.apps.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.AuthUserResponse;
import io.github.herrcht.apps.iam.web.dto.RegisterRequest;
import io.github.herrcht.apps.shared.config.ServerProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserNicknameHistoryRepository nicknameHistoryRepository;

    @Mock
    private AccountSecurityTokenRepository tokenRepository;

    @Mock
    private AccountEmailService accountEmailService;

    @Spy
    private ServerProperties serverProperties = new ServerProperties();

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setUp() {
        serverProperties.setRegistrationEnabled(true);
    }

    @Test
    @DisplayName("Should register user normalizing nickname and email and trigger initial verification")
    void shouldRegisterUserSuccessfully() {
        var request = new RegisterRequest("  Imperador  ", "  IMP@Herrcht.IO ", "secret123", null);
        UUID generatedId = UUID.randomUUID();

        when(userRepository.findByEmailIgnoreCase("imp@herrcht.io")).thenReturn(Optional.empty());
        when(userRepository.existsByNicknameIgnoreCase("Imperador")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(generatedId);
            return u;
        });
        when(nicknameHistoryRepository.existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(eq("Imperador"), any()))
                .thenReturn(false);

        AuthUserResponse response = authService.register(request);

        assertEquals(generatedId, response.id());
        assertEquals("Imperador", response.nickname());
        assertEquals("imp@herrcht.io", response.email());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals("Imperador", captor.getValue().getNickname());
        assertEquals("imp@herrcht.io", captor.getValue().getEmail());
        assertEquals("$2a$hashed", captor.getValue().getPasswordHash());
        verify(accountEmailService).initiateInitialRegistrationVerification(captor.getValue());
    }

    @Test
    @DisplayName("Should claim unverified email from previous account during registration")
    void shouldClaimUnverifiedEmailDuringRegistration() {
        var request = new RegisterRequest("Imperador", "weak@herrcht.io", "secret123", null);
        UUID oldUserId = UUID.randomUUID();
        User weakOwner = User.builder()
                .id(oldUserId)
                .nickname("OldUser")
                .email("weak@herrcht.io")
                .emailVerified(false)
                .build();

        when(userRepository.findByEmailIgnoreCase("weak@herrcht.io")).thenReturn(Optional.of(weakOwner));
        when(userRepository.existsByNicknameIgnoreCase("Imperador")).thenReturn(false);
        when(nicknameHistoryRepository.existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(eq("Imperador"), any()))
                .thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthUserResponse response = authService.register(request);

        assertEquals("weak@herrcht.io", response.email());
        assertNull(weakOwner.getEmail());
        assertFalse(weakOwner.isEmailVerified());
        verify(tokenRepository).invalidateAllActiveForUserAndPurpose(eq(oldUserId), eq(TokenPurpose.EMAIL_VERIFICATION), any());
        verify(userRepository).saveAndFlush(weakOwner);
    }

    @Test
    @DisplayName("Should throw RegistrationDisabledException when registration is disabled")
    void shouldThrowWhenRegistrationDisabled() {
        serverProperties.setRegistrationEnabled(false);
        var request = new RegisterRequest("Imperador", "imp@herrcht.io", "secret123", null);

        assertThrows(RegistrationDisabledException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should throw EmailAlreadyInUseException when verified email is already taken")
    void shouldThrowWhenEmailExists() {
        var request = new RegisterRequest("Imperador", "dup@herrcht.io", "secret123", null);
        User verifiedOwner = User.builder()
                .id(UUID.randomUUID())
                .nickname("VerifiedOwner")
                .email("dup@herrcht.io")
                .emailVerified(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("dup@herrcht.io")).thenReturn(Optional.of(verifiedOwner));

        assertThrows(EmailAlreadyInUseException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should throw NicknameAlreadyInUseException when nickname is already taken")
    void shouldThrowWhenNicknameExists() {
        var request = new RegisterRequest("Imperador", "new@herrcht.io", "secret123", null);
        when(userRepository.findByEmailIgnoreCase("new@herrcht.io")).thenReturn(Optional.empty());
        when(userRepository.existsByNicknameIgnoreCase("Imperador")).thenReturn(true);

        assertThrows(NicknameAlreadyInUseException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }
}