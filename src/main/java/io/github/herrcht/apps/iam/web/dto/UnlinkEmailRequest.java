package io.github.herrcht.apps.iam.web.dto;

public record UnlinkEmailRequest(
        String currentPassword
) {
}