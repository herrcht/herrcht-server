package io.github.herrcht.apps.shared.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // Planet / Colony
    CIVILIZATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Civilization not found for the current user."),
    PLANET_NOT_FOUND(HttpStatus.NOT_FOUND, "Planet not found or does not belong to the current user."),
    BUILDING_UPGRADE_IN_PROGRESS(HttpStatus.CONFLICT, "A building upgrade is already in progress on this game."),
    INSUFFICIENT_CREDITS(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient civilization credits to perform this action."),
    INSUFFICIENT_RESOURCE(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient planetary resource to perform this action."),

    // Generic / Infrastructure
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Request validation failed."),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication is required to access this resource."),
    RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please slow down and try again later."),

    // Identity
    ADMIN_USER_DELETION_FORBIDDEN(HttpStatus.FORBIDDEN, "Users with the ADMIN role cannot be deleted."),
    REGISTRATION_DISABLED(HttpStatus.FORBIDDEN, "New account registration is currently disabled on this server."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password."),
    EMAIL_ALREADY_IN_USE(HttpStatus.CONFLICT, "The provided email address is already in use."),
    NICKNAME_ALREADY_IN_USE(HttpStatus.CONFLICT, "The provided nickname is already in use."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "You do not have permission to perform this action."),
    FEATURE_DISABLED(HttpStatus.FORBIDDEN, "This administrative feature is disabled on this server."),
    ROLE_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested role was not found."),
    ROLE_CODE_ALREADY_IN_USE(HttpStatus.CONFLICT, "The provided role code is already in use."),
    SYSTEM_ROLE_MODIFICATION_FORBIDDEN(HttpStatus.FORBIDDEN, "System roles cannot be modified or deleted."),
    ROLE_IN_USE(HttpStatus.CONFLICT, "Cannot delete a role that is currently assigned to users."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested user was not found."),
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested session was not found."),
    NICKNAME_IN_QUARANTINE(HttpStatus.CONFLICT, "This nickname is currently in quarantine and cannot be used yet."),
    NICKNAME_CHANGE_COOLDOWN(HttpStatus.TOO_MANY_REQUESTS, "You can only change your nickname once every 7 days."),
    MAIL_DELIVERY_DISABLED(HttpStatus.SERVICE_UNAVAILABLE, "Email delivery is currently disabled on this server."),
    INVALID_SECURITY_TOKEN(HttpStatus.BAD_REQUEST, "The provided verification or recovery code is invalid."),
    SECURITY_TOKEN_EXPIRED(HttpStatus.GONE, "The provided verification or recovery code has expired."),
    SECURITY_TOKEN_EXHAUSTED(HttpStatus.TOO_MANY_REQUESTS, "Maximum verification attempts exceeded. Please request a new code."),
    RESEND_COOLDOWN_ACTIVE(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another verification code."),
    NO_PENDING_EMAIL_VERIFICATION(HttpStatus.CONFLICT, "There is no pending email verification for this account."),
    EMAIL_NOT_LINKED(HttpStatus.CONFLICT, "No email address is currently linked to this account."),
    VERIFIED_EMAIL_REQUIRED(HttpStatus.CONFLICT, "A verified email address is required for this operation."),
    PASSWORD_VERIFICATION_CODE_REQUIRED(HttpStatus.BAD_REQUEST, "A verification code sent to your verified email is required to change your password."),
    PASSWORD_UNCHANGED(HttpStatus.BAD_REQUEST, "The new password must be different from your current password."),

    // Mensageria & Chat
    MESSAGE_THREAD_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested message thread was not found."),
    MESSAGE_THREAD_CLOSED(HttpStatus.CONFLICT, "This message thread is closed and no longer accepts replies."),
    MESSAGE_RECIPIENT_NOT_FOUND(HttpStatus.NOT_FOUND, "The message recipient could not be found."),
    SELF_MESSAGE_FORBIDDEN(HttpStatus.BAD_REQUEST, "You cannot send a direct message to yourself."),
    MESSAGE_THREAD_ACCESS_DENIED(HttpStatus.FORBIDDEN, "You do not have permission to access this message thread."),
    CHAT_CHANNEL_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested chat channel does not exist."),
    CHAT_CHANNEL_FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission to access this chat channel."),
    CHAT_DISABLED(HttpStatus.SERVICE_UNAVAILABLE, "Real-time chat is currently disabled on this server."),

    // Moderação & Sanções
    MODERATION_REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested moderation report was not found."),
    MODERATION_REPORT_ALREADY_CLOSED(HttpStatus.CONFLICT, "This moderation report has already been resolved or dismissed."),
    MODERATION_DUPLICATE_REPORT(HttpStatus.CONFLICT, "You already have an open report against this player."),
    MODERATION_REPORT_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "You have submitted too many reports recently. Please try again later."),
    SELF_REPORT_FORBIDDEN(HttpStatus.BAD_REQUEST, "You cannot submit a moderation report against yourself."),
    SELF_SANCTION_FORBIDDEN(HttpStatus.BAD_REQUEST, "You cannot apply a moderation sanction to yourself."),
    MODERATION_SANCTION_NOT_FOUND(HttpStatus.NOT_FOUND, "The requested moderation sanction was not found."),
    MODERATION_SANCTION_NOT_ACTIVE(HttpStatus.CONFLICT, "This moderation sanction is no longer active."),
    MODERATION_SANCTION_INVALID_DURATION(HttpStatus.BAD_REQUEST, "A positive duration is required for temporary sanctions."),
    MODERATION_APPEAL_INVALID_SANCTION(HttpStatus.BAD_REQUEST, "The specified sanction does not belong to you or already has an appeal."),
    ACCOUNT_BANNED(HttpStatus.FORBIDDEN, "Your account is currently suspended or banned from this server."),
    USER_MUTED(HttpStatus.FORBIDDEN, "You are currently muted and cannot send messages.");

    private final HttpStatus defaultStatus;
    private final String defaultDetail;

    public String slug() {
        return name().toLowerCase().replace('_', '-');
    }
}