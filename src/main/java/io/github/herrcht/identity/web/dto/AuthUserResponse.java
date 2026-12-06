package io.github.herrcht.identity.web.dto;

import java.util.UUID;

public record AuthUserResponse(
        UUID id,
        String nickname,
        String email
) {
}