package io.github.herrcht.apps.messaging.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum ChatChannel {
    GLOBAL(false),
    TRADE(false),
    HELP(false),
    STAFF(true);

    private final boolean staffOnly;

    ChatChannel(boolean staffOnly) {
        this.staffOnly = staffOnly;
    }

    public boolean isStaffOnly() {
        return staffOnly;
    }

    public static Optional<ChatChannel> fromCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(c -> c.name().equals(normalized))
                .findFirst();
    }
}