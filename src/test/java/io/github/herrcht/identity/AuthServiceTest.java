package io.github.herrcht.identity;

import io.github.herrcht.identity.domain.UserEntity;
import io.github.herrcht.identity.exception.EmailAlreadyInUseException;
import io.github.herrcht.identity.exception.NicknameAlreadyInUseException;
import io.github.herrcht.identity.exception.RegistrationDisabledException;
import io.github.herrcht.identity.repository.UserRepository;
import io.github.herrcht.identity.service.AuthService;
import io.github.herrcht.identity.web.dto.AuthUserResponse;
import io.github.herrcht.identity.web.dto.ChangeNickname;
import io.github.herrcht.identity.web.dto.RegisterRequest;
import io.github.herrcht.identity.web.dto.UserProfileResponse;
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

import java.time.OffsetDateTime;
import java.util.Optional;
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
        var request = new RegisterRequest("  Imperador  ", "  IMP@Herrcht.IO ", "secret123");
        UUID generatedId = UUID.randomUUID();

        when(userRepository.existsByEmail("imp@herrcht.io")).thenReturn(false);
        when(userRepository.existsByNickname("Imperador")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hashed");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            u.setId(generatedId);
            return u;
        });

        AuthUserResponse response = authService.register(request);

        assertEquals(generatedId, response.id());
        assertEquals("Imperador", response.nickname());
        assertEquals("imp@herrcht.io", response.email());

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        assertEquals("Imperador", captor.getValue().getNickname());
        assertEquals("imp@herrcht.io", captor.getValue().getEmail());
        assertEquals("$2a$hashed", captor.getValue().getPasswordHash());
    }

    @Test
    @DisplayName("Should throw RegistrationDisabledException when registration is disabled")
    void shouldThrowWhenRegistrationDisabled() {
        serverProperties.setRegistrationEnabled(false);
        var request = new RegisterRequest("Imperador", "imp@herrcht.io", "secret123");

        assertThrows(RegistrationDisabledException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should throw EmailAlreadyInUseException when email is already taken")
    void shouldThrowWhenEmailExists() {
        var request = new RegisterRequest("Imperador", "dup@herrcht.io", "secret123");
        when(userRepository.existsByEmail("dup@herrcht.io")).thenReturn(true);

        assertThrows(EmailAlreadyInUseException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should throw NicknameAlreadyInUseException when nickname is already taken")
    void shouldThrowWhenNicknameExists() {
        var request = new RegisterRequest("Imperador", "new@herrcht.io", "secret123");
        when(userRepository.existsByEmail("new@herrcht.io")).thenReturn(false);
        when(userRepository.existsByNickname("Imperador")).thenReturn(true);

        assertThrows(NicknameAlreadyInUseException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should return UserProfileResponse when user exists")
    void shouldReturnUserProfile() {
        UUID userId = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.now();
        UserEntity entity = UserEntity.builder()
                .id(userId)
                .nickname("Imperador")
                .email("imp@herrcht.io")
                .passwordHash("hashed")
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(entity));

        UserProfileResponse profile = authService.getProfile(userId);

        assertEquals(userId, profile.id());
        assertEquals("Imperador", profile.nickname());
        assertEquals("imp@herrcht.io", profile.email());
        assertEquals(createdAt, profile.createdAt());
    }

    @Test
    @DisplayName("Should change nickname when new nickname is available")
    void shouldChangeNicknameSuccessfully() {
        UUID userId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        UserEntity entity = UserEntity.builder()
                .id(userId)
                .nickname("OldNick")
                .email("imp@herrcht.io")
                .passwordHash("hashed")
                .createdAt(now)
                .updatedAt(now)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(entity));
        when(userRepository.existsByNickname("NewImperador")).thenReturn(false);
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UserProfileResponse response = authService.changeNickname(userId, new ChangeNickname("  NewImperador  "));

        assertEquals("NewImperador", response.nickname());
        verify(userRepository).save(entity);
    }

    @Test
    @DisplayName("Should throw NicknameAlreadyInUseException when changing to an existing nickname")
    void shouldThrowWhenChangingToExistingNickname() {
        UUID userId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        UserEntity entity = UserEntity.builder()
                .id(userId)
                .nickname("OldNick")
                .email("imp@herrcht.io")
                .passwordHash("hashed")
                .createdAt(now)
                .updatedAt(now)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(entity));
        when(userRepository.existsByNickname("TakenNick")).thenReturn(true);

        assertThrows(NicknameAlreadyInUseException.class,
                () -> authService.changeNickname(userId, new ChangeNickname("TakenNick")));
        verify(userRepository, never()).save(any());
    }
}