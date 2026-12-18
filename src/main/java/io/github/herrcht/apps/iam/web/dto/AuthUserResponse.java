package io.github.herrcht.apps.iam.web.dto;

import java.util.UUID;

public record AuthUserResponse(
        UUID id,
        String nickname,
        String email,
        boolean emailVerified,
        String preferredLanguage
) {
}