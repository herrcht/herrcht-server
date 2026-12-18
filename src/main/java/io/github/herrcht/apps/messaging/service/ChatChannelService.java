package io.github.herrcht.apps.messaging.service;

import io.github.herrcht.apps.messaging.domain.ChatChannel;
import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.moderation.ModerationEnforcementPort;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatChannelService {

    private final ServerProperties serverProperties;
    private final ModerationEnforcementPort moderationEnforcementPort;

    public List<ChatChannel> listAccessibleChannels(boolean hasStaffPermission) {
        if (!serverProperties.getMessaging().getChat().isEnabled()) {
            return List.of();
        }
        return Arrays.stream(ChatChannel.values())
                .filter(channel -> !channel.isStaffOnly() || hasStaffPermission)
                .toList();
    }

    public ChatChannel validateChannelAccess(String channelCode, boolean hasStaffPermission) {
        return validateChannelAccess(null, channelCode, hasStaffPermission);
    }

    public ChatChannel validateChannelAccess(UUID userId, String channelCode, boolean hasStaffPermission) {
        if (!serverProperties.getMessaging().getChat().isEnabled()) {
            throw new MessagingDomainException(ErrorCode.CHAT_DISABLED);
        }
        ChatChannel channel = ChatChannel.fromCode(channelCode)
                .orElseThrow(() -> {
                    log.warn("Chat audit [CHANNEL_NOT_FOUND]: userId={}, channelCode={}",
                            userId, sanitizeForLog(channelCode));
                    return new MessagingDomainException(ErrorCode.CHAT_CHANNEL_NOT_FOUND);
                });

        if (channel.isStaffOnly() && !hasStaffPermission) {
            log.warn("Chat audit [CHANNEL_ACCESS_DENIED]: userId={}, channel={}", userId, channel.name());
            throw new MessagingDomainException(ErrorCode.CHAT_CHANNEL_FORBIDDEN);
        }
        return channel;
    }

    public EphemeralChatMessage prepareAndLogMessage(
            UUID senderUserId,
            String senderNickname,
            boolean isStaff,
            String channelCode,
            String rawContent
    ) {
        ChatChannel channel = validateChannelAccess(senderUserId, channelCode, isStaff);

        if (rawContent == null || rawContent.isBlank()) {
            throw new IllegalArgumentException("Chat message must not be blank.");
        }
        String sanitized = rawContent.trim();
        int maxLen = serverProperties.getMessaging().getChat().getMaxMessageLength();
        if (sanitized.length() > maxLen) {
            throw new IllegalArgumentException("Chat message exceeds maximum length of " + maxLen + " characters.");
        }

        moderationEnforcementPort.findActiveChatMute(senderUserId).ifPresent(mute -> {
            log.warn("Chat audit [MESSAGE_BLOCKED_MUTED]: channel={}, userId={}, restrictionType={}",
                    channel.name(), senderUserId, mute.type());
            throw new MessagingDomainException(ErrorCode.USER_MUTED,
                    "You are currently muted (" + mute.type() + "). Reason: " + mute.reason());
        });

        EphemeralChatMessage payload = new EphemeralChatMessage(
                UUID.randomUUID(),
                channel,
                senderUserId,
                senderNickname,
                isStaff,
                sanitized,
                Instant.now()
        );

        if (serverProperties.getMessaging().getChat().isLogMessages()) {
            log.info("Chat audit [{}]: messageId={}, userId={}, nickname=\"{}\", staff={}, message={}",
                    channel.name(), payload.id(), senderUserId, sanitizeForLog(senderNickname), isStaff, sanitizeForLog(sanitized));
        }

        return payload;
    }

    private static String sanitizeForLog(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("\\p{Cntrl}", " ");
    }

    public record EphemeralChatMessage(
            UUID id,
            ChatChannel channel,
            UUID senderUserId,
            String senderNickname,
            boolean staff,
            String content,
            Instant sentAt
    ) {}
}