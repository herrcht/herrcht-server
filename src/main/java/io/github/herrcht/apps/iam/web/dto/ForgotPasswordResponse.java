package io.github.herrcht.apps.iam.web.dto;

public record ForgotPasswordResponse(
        String message
) {
    public static ForgotPasswordResponse standard() {
        return new ForgotPasswordResponse(
                "If an account with that email address is registered and verified, a password recovery code has been sent."
        );
    }
}