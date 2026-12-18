package io.github.herrcht.apps.iam.web.dto;

import java.time.OffsetDateTime;

public record PasswordCodeResponse(
        boolean verificationSent,
        OffsetDateTime expiresAt,
        OffsetDateTime resendAvailableAt
) {
}