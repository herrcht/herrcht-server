package io.github.herrcht.iam.web.dto;

public record UnlinkEmailRequest(
        String currentPassword
) {
}