package io.github.herrcht.iam.web.dto;

import io.github.herrcht.shared.validation.ValidNickname;
import jakarta.validation.constraints.NotBlank;

public record ChangeNickname(
        @NotBlank(message = "Nickname is required")
        @ValidNickname
        String nickname
) {
}