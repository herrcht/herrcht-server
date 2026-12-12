package io.github.herrcht.messaging.service;

import io.github.herrcht.messaging.domain.ChatChannel;
import io.github.herrcht.messaging.exception.MessagingDomainException;
import io.github.herrcht.moderation.ModerationEnforcementPort;
import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.shared.exception.ErrorCode;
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
        if (!serverProperties.getMessaging().getChat().isEnabled()) {
            throw new MessagingDomainException(ErrorCode.CHAT_DISABLED);
        }
        ChatChannel channel = ChatChannel.fromCode(channelCode)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.CHAT_CHANNEL_NOT_FOUND));

        if (channel.isStaffOnly() && !hasStaffPermission) {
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
        ChatChannel channel = validateChannelAccess(channelCode, isStaff);

        if (rawContent == null || rawContent.isBlank()) {
            throw new IllegalArgumentException("Chat message must not be blank.");
        }
        String sanitized = rawContent.trim();
        int maxLen = serverProperties.getMessaging().getChat().getMaxMessageLength();
        if (sanitized.length() > maxLen) {
            throw new IllegalArgumentException("Chat message exceeds maximum length of " + maxLen + " characters.");
        }

        EphemeralChatMessage payload = new EphemeralChatMessage(
                UUID.randomUUID(),
                channel,
                senderUserId,
                senderNickname,
                isStaff,
                sanitized,
                Instant.now()
        );

        moderationEnforcementPort.findActiveChatMute(senderUserId).ifPresent(mute -> {
            throw new MessagingDomainException(ErrorCode.USER_MUTED,
                    "You are currently muted (" + mute.type() + "). Reason: " + mute.reason());
        });

        if (serverProperties.getMessaging().getChat().isLogMessages()) {
            log.info("Chat audit [{}]: userId={}, nickname={}, message={}",
                    channel.name(), senderUserId, senderNickname, sanitized);
        }

        return payload;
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