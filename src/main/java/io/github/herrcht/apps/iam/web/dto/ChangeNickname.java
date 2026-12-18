package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.shared.validation.ValidNickname;
import jakarta.validation.constraints.NotBlank;

public record ChangeNickname(
        @NotBlank(message = "Nickname is required")
        @ValidNickname
        String nickname
) {
}