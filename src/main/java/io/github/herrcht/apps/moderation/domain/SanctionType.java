package io.github.herrcht.apps.moderation.domain;

public enum SanctionType {
    WARNING,
    CHAT_MUTE,
    TEMPORARY_BAN,
    PERMANENT_BAN;

    public boolean blocksLogin() {
        return this == TEMPORARY_BAN || this == PERMANENT_BAN;
    }

    public boolean blocksChat() {
        return this == CHAT_MUTE || blocksLogin();
    }
}