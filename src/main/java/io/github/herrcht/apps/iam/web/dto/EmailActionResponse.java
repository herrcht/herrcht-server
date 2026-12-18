package io.github.herrcht.apps.iam.web.dto;

import java.time.OffsetDateTime;

public record EmailActionResponse(
        String email,
        boolean emailVerified,
        boolean verificationSent,
        OffsetDateTime expiresAt,
        OffsetDateTime resendAvailableAt
) {
}