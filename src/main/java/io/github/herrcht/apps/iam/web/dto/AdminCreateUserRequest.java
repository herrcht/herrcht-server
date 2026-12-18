package io.github.herrcht.apps.iam.web.dto;

import io.github.herrcht.apps.shared.validation.ValidLanguageCode;
import io.github.herrcht.apps.shared.validation.ValidNickname;
import io.github.herrcht.apps.shared.validation.ValidPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AdminCreateUserRequest(
        @NotBlank(message = "Nickname is required.")
        @ValidNickname
        String nickname,

        @Email(message = "Invalid email format.")
        @Size(max = 255, message = "Email must not exceed 255 characters.")
        String email,

        @NotBlank(message = "Password is required.")
        @ValidPassword
        String password,

        UUID roleId,

        @ValidLanguageCode
        String preferredLanguage
) {
}