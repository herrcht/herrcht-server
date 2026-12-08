package io.github.herrcht.shared.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // Planet / Colony
    CIVILIZATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Civilization not found for the current user."),
    PLANET_NOT_FOUND(HttpStatus.NOT_FOUND, "Planet not found or does not belong to the current user."),
    BUILDING_UPGRADE_IN_PROGRESS(HttpStatus.CONFLICT, "A building upgrade is already in progress on this planet."),
    INSUFFICIENT_CREDITS(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient civilization credits to perform this action."),
    INSUFFICIENT_RESOURCE(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient planetary resource to perform this action."),

    // Generic / Infrastructure
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Request validation failed."),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication is required to access this resource."),
    RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please slow down and try again later."),

    // Identity
    REGISTRATION_DISABLED(HttpStatus.FORBIDDEN, "New account registration is currently disabled on this server."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password."),
    EMAIL_ALREADY_IN_USE(HttpStatus.CONFLICT, "The provided email address is already in use."),
    NICKNAME_ALREADY_IN_USE(HttpStatus.CONFLICT, "The provided nickname is already in use.");

    private final HttpStatus defaultStatus;
    private final String defaultDetail;

    public String slug() {
        return name().toLowerCase().replace('_', '-');
    }
}