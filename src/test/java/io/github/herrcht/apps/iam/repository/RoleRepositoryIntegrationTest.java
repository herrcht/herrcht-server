package io.github.herrcht.apps.iam.repository;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RoleRepositoryIntegrationTest {

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void shouldSeedConsolidationRolesWithSingleConsolidationPermissionEach() {
        Role player = roleRepository.findByCode("PLAYER").orElseThrow();
        Role moderator = roleRepository.findByCode("MODERATOR").orElseThrow();
        Role admin = roleRepository.findByCode("ADMIN").orElseThrow();

        assertThat(player.isSystem()).isTrue();
        assertThat(player.getPermissions()).containsExactly(Permission.ROLE_PLAYER);

        assertThat(moderator.isSystem()).isTrue();
        assertThat(moderator.getPermissions()).containsExactly(Permission.ROLE_MODERATOR);

        assertThat(admin.isSystem()).isTrue();
        assertThat(admin.getPermissions()).containsExactly(Permission.ROLE_ADMIN);
    }

    @Test
    void shouldPersistAndLoadUserWithAssignedRoleAndFallbackWhenUnassigned() {
        Role admin = roleRepository.findByCode("ADMIN").orElseThrow();

        User regularUser = userRepository.saveAndFlush(User.builder()
                .nickname("RegularPlayer")
                .email("regular@herrcht.io")
                .passwordHash("hash1")
                .build());

        User adminUser = userRepository.saveAndFlush(User.builder()
                .nickname("ServerAdmin")
                .email("admin@herrcht.io")
                .passwordHash("hash2")
                .role(admin)
                .build());

        AuthenticatedUser regularPrincipal = new AuthenticatedUser(
                userRepository.findById(regularUser.getId()).orElseThrow()
        );
        AuthenticatedUser adminPrincipal = new AuthenticatedUser(
                userRepository.findById(adminUser.getId()).orElseThrow()
        );

        assertThat(regularPrincipal.getRoleCode()).isEqualTo("PLAYER");
        assertThat(regularPrincipal.getPermissions()).containsExactly(Permission.ROLE_PLAYER);

        assertThat(adminPrincipal.getRoleCode()).isEqualTo("ADMIN");
        assertThat(adminPrincipal.hasPermission(Permission.ROLE_ADMIN)).isTrue();
        assertThat(adminPrincipal.hasPermission(Permission.ROLE_MANAGE)).isTrue();
        assertThat(adminPrincipal.hasPermission(Permission.USER_DELETE)).isTrue();
    }
}