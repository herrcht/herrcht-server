package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class AuthenticatedUserRbacTest {

    @Test
    void shouldFallbackToRolePlayerOnlyWhenUserRoleIsNull() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .nickname("Pilot_One")
                .email("pilot@herrcht.io")
                .passwordHash("hashed")
                .role(null)
                .build();

        AuthenticatedUser principal = new AuthenticatedUser(user);

        assertThat(principal.getRoleCode()).isEqualTo("PLAYER");
        assertThat(principal.getPermissions()).containsExactly(Permission.ROLE_PLAYER);
        assertThat(principal.hasPermission(Permission.ROLE_MANAGE)).isFalse();
        assertThat(principal.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_PLAYER");
    }

    @Test
    void shouldExpandRoleAdminToAllEffectivePermissions() {
        Role adminRole = Role.builder()
                .id(UUID.randomUUID())
                .code("ADMIN")
                .name("Administrator")
                .system(true)
                .priority(100)
                .permissions(Set.of(Permission.ROLE_ADMIN))
                .build();

        User user = User.builder()
                .id(UUID.randomUUID())
                .nickname("GrandAdmiral")
                .email("admin@herrcht.io")
                .passwordHash("hashed")
                .role(adminRole)
                .build();

        AuthenticatedUser principal = new AuthenticatedUser(user);

        assertThat(principal.getRoleCode()).isEqualTo("ADMIN");
        assertThat(principal.hasPermission(Permission.ROLE_ADMIN)).isTrue();
        assertThat(principal.hasPermission(Permission.ROLE_MANAGE)).isTrue();
        assertThat(principal.hasPermission(Permission.USER_DELETE)).isTrue();
        assertThat(principal.hasPermission(Permission.ROLE_PLAYER)).isFalse();
        assertThat(principal.hasPermission(Permission.ROLE_MODERATOR)).isFalse();
    }

    @Test
    void shouldExposeOnlyAssignedGranularPermissionsForCustomRoles() {
        Role supportRole = Role.builder()
                .id(UUID.randomUUID())
                .code("SUPPORT")
                .name("Support Agent")
                .system(false)
                .priority(20)
                .permissions(Set.of(
                        Permission.USER_VIEW_DETAILS,
                        Permission.USER_VIEW_SESSIONS
                ))
                .build();

        User user = User.builder()
                .id(UUID.randomUUID())
                .nickname("Helper_01")
                .email("helper@herrcht.io")
                .passwordHash("hashed")
                .role(supportRole)
                .build();

        AuthenticatedUser principal = new AuthenticatedUser(user);

        Set<String> authorityNames = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertThat(authorityNames).containsExactlyInAnyOrder(
                "USER_VIEW_DETAILS",
                "USER_VIEW_SESSIONS"
        );
    }
}