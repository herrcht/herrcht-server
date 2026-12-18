package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.exception.RoleCodeAlreadyInUseException;
import io.github.herrcht.apps.iam.exception.RoleInUseException;
import io.github.herrcht.apps.iam.exception.SystemRoleModificationForbiddenException;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private RoleService roleService;

    @Test
    @DisplayName("Should create custom role normalizing code and stripping consolidation permissions")
    void shouldCreateCustomRoleSanitizingPermissions() {
        when(roleRepository.existsByCode("SUPPORT_LEAD")).thenReturn(false);
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> inv.getArgument(0));

        Role created = roleService.createRole(
                "  support_lead ",
                "Support Lead",
                "Handles support tickets",
                25,
                Set.of(Permission.USER_VIEW_DETAILS, Permission.ROLE_ADMIN)
        );

        assertEquals("SUPPORT_LEAD", created.getCode());
        assertFalse(created.isSystem());
        assertEquals(Set.of(Permission.USER_VIEW_DETAILS), created.getPermissions());
    }

    @Test
    @DisplayName("Should throw RoleCodeAlreadyInUseException when code is duplicated")
    void shouldThrowWhenRoleCodeExists() {
        when(roleRepository.existsByCode("ADMIN")).thenReturn(true);

        assertThrows(RoleCodeAlreadyInUseException.class,
                () -> roleService.createRole("admin", "Dup", null, 10, Set.of()));
    }

    @Test
    @DisplayName("Should forbid modifying or deleting system roles")
    void shouldForbidModifyingOrDeletingSystemRoles() {
        UUID adminId = UUID.randomUUID();
        Role systemAdmin = Role.builder()
                .id(adminId)
                .code("ADMIN")
                .name("Administrator")
                .system(true)
                .build();

        when(roleRepository.findById(adminId)).thenReturn(Optional.of(systemAdmin));

        assertThrows(SystemRoleModificationForbiddenException.class,
                () -> roleService.updateRole(adminId, "Hacked", null, 1, Set.of()));
        assertThrows(SystemRoleModificationForbiddenException.class,
                () -> roleService.deleteRole(adminId));
    }

    @Test
    @DisplayName("Should forbid deleting custom role currently assigned to users")
    void shouldForbidDeletingRoleInUse() {
        UUID customId = UUID.randomUUID();
        Role customRole = Role.builder()
                .id(customId)
                .code("HELPER")
                .name("Helper")
                .system(false)
                .build();

        when(roleRepository.findById(customId)).thenReturn(Optional.of(customRole));
        when(userRepository.existsByRoleId(customId)).thenReturn(true);

        assertThrows(RoleInUseException.class, () -> roleService.deleteRole(customId));
        verify(roleRepository, never()).delete(any());
    }
}