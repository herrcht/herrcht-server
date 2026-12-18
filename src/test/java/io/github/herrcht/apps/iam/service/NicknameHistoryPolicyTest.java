package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.domain.UserNicknameHistory;
import io.github.herrcht.apps.iam.exception.NicknameChangeCooldownException;
import io.github.herrcht.apps.iam.exception.NicknameInQuarantineException;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.ChangeNickname;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NicknameHistoryPolicyTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private UserNicknameHistoryRepository nicknameHistoryRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private SessionService sessionService;

    private UserService userService;

    @BeforeEach
    void setUp() {
        ServerProperties serverProperties = new ServerProperties();
        userService = new UserService(
                userRepository,
                roleRepository,
                passwordEncoder,
                serverProperties,
                sessionService,
                nicknameHistoryRepository
        );
    }

    @Test
    @DisplayName("Should record nickname history with 3-month quarantine on valid change")
    void shouldRecordHistoryAndQuarantineOldNickname() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).nickname("OldPilot").email("p@herrcht.io").passwordHash("h").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(nicknameHistoryRepository.findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(userId))
                .thenReturn(Optional.empty());
        when(userRepository.existsByNicknameIgnoreCase("NewPilot")).thenReturn(false);
        when(nicknameHistoryRepository.existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(eq("NewPilot"), any()))
                .thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = userService.changeNickname(userId, new ChangeNickname("NewPilot"));

        assertEquals("NewPilot", response.nickname());

        ArgumentCaptor<UserNicknameHistory> captor = ArgumentCaptor.forClass(UserNicknameHistory.class);
        verify(nicknameHistoryRepository).save(captor.capture());
        UserNicknameHistory savedHistory = captor.getValue();

        assertEquals(userId, savedHistory.getUserId());
        assertEquals("OldPilot", savedHistory.getOldNickname());
        assertEquals("NewPilot", savedHistory.getNewNickname());
        assertFalse(savedHistory.isAdministrative());
        assertTrue(savedHistory.getQuarantineUntil().isAfter(savedHistory.getChangedAt().plusDays(85)));
    }

    @Test
    @DisplayName("Should reject self nickname change within 7-day cooldown")
    void shouldRejectChangeWithinCooldown() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).nickname("CurrentNick").email("p@herrcht.io").passwordHash("h").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(nicknameHistoryRepository.findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(userId))
                .thenReturn(Optional.of(UserNicknameHistory.builder()
                        .userId(userId)
                        .oldNickname("PrevNick")
                        .newNickname("CurrentNick")
                        .changedAt(OffsetDateTime.now().minusDays(2))
                        .quarantineUntil(OffsetDateTime.now().plusMonths(3))
                        .build()));

        NicknameChangeCooldownException ex = assertThrows(
                NicknameChangeCooldownException.class,
                () -> userService.changeNickname(userId, new ChangeNickname("AnotherNick"))
        );
        assertEquals(ErrorCode.NICKNAME_CHANGE_COOLDOWN, ex.getErrorCode());
    }

    @Test
    @DisplayName("Should reject nickname currently in quarantine")
    void shouldRejectQuarantinedNickname() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).nickname("PilotA").email("a@herrcht.io").passwordHash("h").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(nicknameHistoryRepository.findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(userId))
                .thenReturn(Optional.empty());
        when(userRepository.existsByNicknameIgnoreCase("ReservedNick")).thenReturn(false);
        when(nicknameHistoryRepository.existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(eq("ReservedNick"), any()))
                .thenReturn(true);

        NicknameInQuarantineException ex = assertThrows(
                NicknameInQuarantineException.class,
                () -> userService.changeNickname(userId, new ChangeNickname("ReservedNick"))
        );
        assertEquals(ErrorCode.NICKNAME_IN_QUARANTINE, ex.getErrorCode());
    }
}