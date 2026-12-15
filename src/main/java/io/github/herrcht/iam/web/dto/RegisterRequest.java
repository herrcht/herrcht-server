package io.github.herrcht.iam.web.dto;

import io.github.herrcht.shared.validation.ValidNickname;
import io.github.herrcht.shared.validation.ValidPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record RegisterRequest(
        @NotBlank(message = "Nickname is required")
        @ValidNickname
        String nickname,

        @Email(message = "Invalid email format")
        String email,

        @NotBlank(message = "Password is required")
        @ValidPassword
        String password
) {
}