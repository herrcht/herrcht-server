package io.github.herrcht.iam;

import io.github.herrcht.iam.domain.Role;
import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.AdminFeatureDisabledException;
import io.github.herrcht.iam.exception.AdminUserDeletionForbiddenException;
import io.github.herrcht.iam.exception.NicknameAlreadyInUseException;
import io.github.herrcht.iam.exception.UserNotFoundException;
import io.github.herrcht.iam.repository.RoleRepository;
import io.github.herrcht.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.service.SessionService;
import io.github.herrcht.iam.service.UserService;
import io.github.herrcht.iam.web.dto.ChangeNickname;
import io.github.herrcht.iam.web.dto.UserProfileResponse;
import io.github.herrcht.shared.config.ServerProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private SessionService sessionService;

    @Mock
    private UserNicknameHistoryRepository nicknameHistoryRepository;

    @Spy
    private ServerProperties serverProperties = new ServerProperties();

    @InjectMocks
    private UserService userService;

    @Test
    @DisplayName("Should return UserProfileResponse with PLAYER fallback when user exists")
    void shouldReturnUserProfile() {
        UUID userId = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.now();
        User entity = User.builder()
                .id(userId)
                .nickname("Imperador")
                .email("imp@herrcht.io")
                .passwordHash("hashed")
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(entity));
        when(nicknameHistoryRepository.findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(userId))
                .thenReturn(Optional.empty());

        UserProfileResponse profile = userService.getProfile(userId);

        assertEquals(userId, profile.id());
        assertEquals("Imperador", profile.nickname());
        assertEquals("PLAYER", profile.role());
        assertNull(profile.nextNicknameChangeAt());
        assertEquals(createdAt, profile.createdAt());
    }

    @Test
    @DisplayName("Should throw UserNotFoundException when profile user does not exist")
    void shouldThrowWhenProfileUserNotFound() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> userService.getProfile(userId));
    }

    @Test
    @DisplayName("Should search users by nickname or email when query is provided")
    void shouldSearchUsersWhenQueryProvided() {
        Pageable pageable = PageRequest.of(0, 20);
        User found = User.builder()
                .id(UUID.randomUUID())
                .nickname("StarCommander")
                .email("star@herrcht.io")
                .passwordHash("hashed")
                .build();

        when(userRepository.findByNicknameContainingIgnoreCaseOrEmailContainingIgnoreCase("star", "star", pageable))
                .thenReturn(new PageImpl<>(List.of(found)));

        Page<UserProfileResponse> result = userService.listUsers("  star ", pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals("StarCommander", result.getContent().getFirst().nickname());
        verify(userRepository, never()).findAll(pageable);
    }

    @Test
    @DisplayName("Should list all users when query is blank")
    void shouldListAllUsersWhenQueryBlank() {
        Pageable pageable = PageRequest.of(0, 20);
        when(userRepository.findAll(pageable)).thenReturn(Page.empty(pageable));

        Page<UserProfileResponse> result = userService.listUsers("   ", pageable);

        assertTrue(result.isEmpty());
        verify(userRepository).findAll(pageable);
    }

    @Test
    @DisplayName("Should change own nickname when new nickname is available")
    void shouldChangeNicknameSuccessfully() {
        UUID userId = UUID.randomUUID();
        User entity = User.builder()
                .id(userId)
                .nickname("OldNick")
                .email("imp@herrcht.io")
                .passwordHash("hashed")
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(entity));
        when(nicknameHistoryRepository.findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(userId))
                .thenReturn(Optional.empty());
        when(userRepository.existsByNicknameIgnoreCase("NewImperador")).thenReturn(false);
        when(nicknameHistoryRepository.existsByOldNicknameIgnoreCaseAndQuarantineUntilAfter(eq("NewImperador"), any()))
                .thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserProfileResponse response = userService.changeNickname(userId, new ChangeNickname("  NewImperador  "));

        assertEquals("NewImperador", response.nickname());
        verify(nicknameHistoryRepository).save(any());
        verify(userRepository).save(entity);
    }

    @Test
    @DisplayName("Should throw NicknameAlreadyInUseException when changing to an existing nickname")
    void shouldThrowWhenChangingToExistingNickname() {
        UUID userId = UUID.randomUUID();
        User entity = User.builder()
                .id(userId)
                .nickname("OldNick")
                .email("imp@herrcht.io")
                .passwordHash("hashed")
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(entity));
        when(nicknameHistoryRepository.findFirstByUserIdAndAdministrativeFalseOrderByChangedAtDesc(userId))
                .thenReturn(Optional.empty());
        when(userRepository.existsByNicknameIgnoreCase("TakenNick")).thenReturn(true);

        assertThrows(NicknameAlreadyInUseException.class,
                () -> userService.changeNickname(userId, new ChangeNickname("TakenNick")));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should assign role and revoke active sessions of target user")
    void shouldAssignRoleAndRevokeSessions() {
        UUID userId = UUID.randomUUID();
        UUID modRoleId = UUID.randomUUID();
        Role modRole = Role.builder()
                .id(modRoleId)
                .code("MODERATOR")
                .name("Moderator")
                .system(true)
                .permissions(Set.of(Permission.ROLE_MODERATOR))
                .build();

        User entity = User.builder()
                .id(userId)
                .nickname("Guard")
                .email("guard@herrcht.io")
                .passwordHash("hashed")
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(entity));
        when(roleRepository.findById(modRoleId)).thenReturn(Optional.of(modRole));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserProfileResponse response = userService.assignRole(userId, modRoleId);

        assertEquals("MODERATOR", response.role());
        verify(sessionService).revokeAllByPrincipalEmail("guard@herrcht.io", userId, "ROLE_CHANGED");
    }

    @Test
    @DisplayName("Should enforce ServerProperties admin flags for rename, password reset, and delete")
    void shouldEnforceAdminFeatureFlags() {
        UUID userId = UUID.randomUUID();
        serverProperties.getAdmin().setUserRenameEnabled(false);
        serverProperties.getAdmin().setUserPasswordResetEnabled(false);
        serverProperties.getAdmin().setUserDeleteEnabled(false);

        assertThrows(AdminFeatureDisabledException.class,
                () -> userService.adminChangeNickname(userId, "ForcedNick"));
        assertThrows(AdminFeatureDisabledException.class,
                () -> userService.adminResetPassword(userId, "NewPass123!"));
        assertThrows(AdminFeatureDisabledException.class,
                () -> userService.deleteUser(userId));

        verify(userRepository, never()).findById(any());
    }

    @Test
    @DisplayName("Should forbid deleting users with ADMIN role even when delete feature is enabled")
    void shouldForbidDeletingAdminUser() {
        UUID adminId = UUID.randomUUID();
        serverProperties.getAdmin().setUserDeleteEnabled(true);

        Role adminRole = Role.builder()
                .id(UUID.randomUUID())
                .code("ADMIN")
                .name("Administrator")
                .system(true)
                .permissions(Set.of(Permission.ROLE_ADMIN))
                .build();

        User adminUser = User.builder()
                .id(adminId)
                .nickname("GrandAdmiral")
                .email("admin@herrcht.io")
                .passwordHash("hashed")
                .role(adminRole)
                .build();

        when(userRepository.findById(adminId)).thenReturn(Optional.of(adminUser));

        assertThrows(AdminUserDeletionForbiddenException.class, () -> userService.deleteUser(adminId));
        verify(userRepository, never()).delete(any());
        verify(sessionService, never()).revokeAllByPrincipalEmail(any());
    }

    @Test
    @DisplayName("Should delete non-admin user and revoke all active sessions when enabled")
    void shouldDeleteRegularUserWhenEnabled() {
        UUID userId = UUID.randomUUID();
        serverProperties.getAdmin().setUserDeleteEnabled(true);

        User regularUser = User.builder()
                .id(userId)
                .nickname("Pilot_X")
                .email("pilotx@herrcht.io")
                .passwordHash("hashed")
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(regularUser));

        userService.deleteUser(userId);

        verify(userRepository).delete(regularUser);
        verify(sessionService).revokeAllByPrincipalEmail("pilotx@herrcht.io", userId, "ACCOUNT_DELETED");
    }
}