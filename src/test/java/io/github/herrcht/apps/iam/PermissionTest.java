package io.github.herrcht.apps.iam;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PermissionTest {

    @Test
    @DisplayName("Should fallback to ROLE_PLAYER when role is PLAYER and no explicit permissions exist")
    void shouldFallbackToRolePlayer() {
        Set<Permission> effective = Permission.resolveEffectivePermissions(Permission.DEFAULT_ROLE_CODE, Set.of());
        assertEquals(Set.of(Permission.ROLE_PLAYER), effective);
    }

    @Test
    @DisplayName("Should expand ROLE_MODERATOR into all moderation, staff chat, and broadcast permissions")
    void shouldExpandRoleModeratorPermissions() {
        Set<Permission> effective = Permission.resolveEffectivePermissions("MODERATOR", Set.of(Permission.ROLE_MODERATOR));

        assertTrue(effective.contains(Permission.ROLE_MODERATOR));
        assertTrue(effective.contains(Permission.MODERATION_REPORT_MANAGE));
        assertTrue(effective.contains(Permission.MODERATION_SANCTION_ISSUE));
        assertTrue(effective.contains(Permission.MODERATION_APPEAL_MANAGE));
        assertTrue(effective.contains(Permission.CHAT_STAFF_ACCESS));
        assertTrue(effective.contains(Permission.MESSAGING_SYSTEM_BROADCAST));
        assertFalse(effective.contains(Permission.ROLE_ADMIN));
    }

    @Test
    @DisplayName("Should expand ROLE_ADMIN into all granular permissions excluding consolidation markers")
    void shouldExpandRoleAdminToAllPermissions() {
        Set<Permission> effective = Permission.resolveEffectivePermissions("ADMIN", Set.of(Permission.ROLE_ADMIN));

        assertTrue(effective.contains(Permission.ROLE_ADMIN));
        assertTrue(effective.contains(Permission.MODERATION_SANCTION_ISSUE));
        assertTrue(effective.contains(Permission.MESSAGING_SYSTEM_BROADCAST));
        assertTrue(effective.contains(Permission.SERVER_CONFIG_MANAGE));
        assertFalse(effective.contains(Permission.ROLE_PLAYER));
        assertFalse(effective.contains(Permission.ROLE_MODERATOR));
    }
}