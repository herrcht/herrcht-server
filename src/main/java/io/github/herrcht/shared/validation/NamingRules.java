package io.github.herrcht.shared.validation;

import java.util.regex.Pattern;

public final class NamingRules {

    public static final int NICKNAME_MIN_LENGTH = 3;
    public static final int NICKNAME_MAX_LENGTH = 50;
    /**
     * Nickname: 3..50 chars, starts/ends with Unicode letter or digit,
     * allows letters, digits, single spaces, underscores and hyphens.
     */
    public static final Pattern NICKNAME_PATTERN = Pattern.compile(
            "^(?!.* {2})[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{1,48}[\\p{L}\\p{N}]$"
    );
    public static final int COLONY_NAME_MIN_LENGTH = 3;
    public static final int COLONY_NAME_MAX_LENGTH = 40;
    /**
     * Colony name: 3..40 chars, starts/ends with Unicode letter or digit,
     * allows letters, digits, single spaces, hyphens and apostrophes.
     */
    public static final Pattern COLONY_NAME_PATTERN = Pattern.compile(
            "^(?!.* {2})[\\p{L}\\p{N}][\\p{L}\\p{N} '-]{1,38}[\\p{L}\\p{N}]$"
    );

    private NamingRules() {
    }
}