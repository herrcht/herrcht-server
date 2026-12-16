package io.github.herrcht.iam.web.dto;

import java.time.OffsetDateTime;

public record PasswordCodeResponse(
        boolean verificationSent,
        OffsetDateTime expiresAt,
        OffsetDateTime resendAvailableAt
) {
}