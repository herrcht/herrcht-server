package io.github.herrcht.identity.web.dto;

import io.github.herrcht.shared.validation.ValidNickname;
import jakarta.validation.constraints.NotBlank;

public record ChangeNickname(
        @NotBlank(message = "Nickname is required")
        @ValidNickname
        String nickname
) {
}