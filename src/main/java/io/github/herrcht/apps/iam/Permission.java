package io.github.herrcht.apps.iam;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

public enum Permission {
    // Permissões de Consolidação (Roles Nativas)
    ROLE_PLAYER,
    ROLE_MODERATOR,
    ROLE_ADMIN,

    // Permissões Granulares (para Roles Customizadas)
    ROLE_VIEW,
    ROLE_MANAGE,
    USER_ASSIGN_ROLE,
    USER_VIEW_DETAILS,
    USER_EDIT_LANGUAGE,
    USER_CREATE,
    USER_RENAME_OVERRIDE,
    USER_PASSWORD_RESET,
    USER_DELETE,
    USER_VIEW_SESSIONS,
    USER_REVOKE_SESSIONS,
    SERVER_CONFIG_MANAGE,

    // Mensageria & Moderação
    MESSAGING_SYSTEM_BROADCAST,
    MODERATION_APPEAL_MANAGE,
    MODERATION_REPORT_MANAGE,
    MODERATION_SANCTION_ISSUE,
    CHAT_STAFF_ACCESS;

    public static final String DEFAULT_ROLE_CODE = "PLAYER";

    public static Set<Permission> resolveEffectivePermissions(String roleCode, Set<Permission> assignedPermissions) {
        EnumSet<Permission> effective = EnumSet.noneOf(Permission.class);
        if (assignedPermissions != null) {
            effective.addAll(assignedPermissions);
        }

        // Fallback quando user.role == null
        if (effective.isEmpty() && DEFAULT_ROLE_CODE.equals(roleCode)) {
            effective.add(ROLE_PLAYER);
        }

        // ROLE_ADMIN equivale a todas as permissões do sistema
        if (effective.contains(ROLE_ADMIN)) {
            effective.addAll(EnumSet.allOf(Permission.class));
            effective.remove(ROLE_PLAYER);
            effective.remove(ROLE_MODERATOR);
            return Collections.unmodifiableSet(effective);
        }

        // ROLE_MODERATOR recebe automaticamente todas as permissões de moderação e canal staff
        if (effective.contains(ROLE_MODERATOR)) {
            effective.add(MODERATION_REPORT_MANAGE);
            effective.add(MODERATION_SANCTION_ISSUE);
            effective.add(MODERATION_APPEAL_MANAGE);
            effective.add(CHAT_STAFF_ACCESS);
            effective.add(MESSAGING_SYSTEM_BROADCAST);
        }

        return Collections.unmodifiableSet(effective);
    }
}