package io.github.herrcht.iam;

import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.EmailAlreadyInUseException;
import io.github.herrcht.iam.exception.NicknameAlreadyInUseException;
import io.github.herrcht.iam.exception.RegistrationDisabledException;
import io.github.herrcht.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.service.AuthService;
import io.github.herrcht.iam.web.dto.AuthUserResponse;
import io.github.herrcht.iam.web.dto.RegisterRequest;
import io.github.herrcht.shared.config.ServerProperties;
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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock private UserNicknameHistoryRepository nicknameHistoryRepository;

    @Spy
    private ServerProperties serverProperties = new ServerProperties();

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setUp() {
        serverProperties.setRegistrationEnabled(true);
    }

    @Test
    @DisplayName("Should register user normalizing nickname and email")
    void shouldRegisterUserSuccessfully() {
        var request = new RegisterRequest("  Imperador  ", "  IMP@Herrcht.IO ", "secret123", null);
        UUID generatedId = UUID.randomUUID();

        when(userRepository.existsByEmail("imp@herrcht.io")).thenReturn(false);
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
    @DisplayName("Should throw EmailAlreadyInUseException when email is already taken")
    void shouldThrowWhenEmailExists() {
        var request = new RegisterRequest("Imperador", "dup@herrcht.io", "secret123", null);
        when(userRepository.existsByEmail("dup@herrcht.io")).thenReturn(true);

        assertThrows(EmailAlreadyInUseException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should throw NicknameAlreadyInUseException when nickname is already taken")
    void shouldThrowWhenNicknameExists() {
        var request = new RegisterRequest("Imperador", "new@herrcht.io", "secret123", null);
        when(userRepository.existsByEmail("new@herrcht.io")).thenReturn(false);
        when(userRepository.existsByNicknameIgnoreCase("Imperador")).thenReturn(true);

        assertThrows(NicknameAlreadyInUseException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }
}