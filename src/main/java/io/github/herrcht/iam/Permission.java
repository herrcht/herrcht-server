package io.github.herrcht.iam;

public enum Permission {
    // Permissões de Consolidação (Roles Nativas)
    ROLE_PLAYER,                  // Equivale às permissões padrão de jogador
    ROLE_MODERATOR,               // Equivale às permissões padrão de moderação (módulo futuro)
    ROLE_ADMIN,                   // Super-permissão: equivale a TODAS as permissões do sistema

    // Permissões Granulares (para Roles Customizadas)
    ROLE_VIEW,
    ROLE_MANAGE,
    USER_ASSIGN_ROLE,
    USER_VIEW_DETAILS,
    USER_CREATE,
    USER_RENAME_OVERRIDE,
    USER_PASSWORD_RESET,
    USER_DELETE,
    USER_VIEW_SESSIONS,
    USER_REVOKE_SESSIONS,
    SERVER_CONFIG_MANAGE,

    // Mensageria & Moderação
    MODERATION_APPEAL_MANAGE,
    CHAT_STAFF_ACCESS,
}