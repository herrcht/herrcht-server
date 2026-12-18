package io.github.herrcht.apps.messaging.web.dto;

import io.github.herrcht.apps.messaging.domain.*;
import io.github.herrcht.apps.messaging.service.ChatChannelService;
import io.github.herrcht.apps.messaging.service.MessagingService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ThreadResponse {

    private ThreadResponse() {}

    public record ParticipantDto(UUID userId, String nickname, ParticipantRole role) {
        public static ParticipantDto from(MessagingService.ParticipantView view) {
            return new ParticipantDto(view.userId(), view.nickname(), view.role());
        }
    }

    public record MessageDto(
            UUID id,
            UUID senderUserId,
            String senderNickname,
            SenderType senderType,
            String body,
            Instant createdAt
    ) {
        public static MessageDto from(MessagingService.MessageView view) {
            return new MessageDto(
                    view.id(),
                    view.senderUserId(),
                    view.senderNickname(),
                    view.senderType(),
                    view.body(),
                    view.createdAt()
            );
        }
    }

    public record InboxItemDto(
            UUID id,
            ChannelType channelType,
            String subject,
            ThreadStatus status,
            String referenceType,
            UUID referenceId,
            String lastMessagePreview,
            boolean unread,
            boolean archived,
            Instant lastMessageAt,
            Instant createdAt,
            List<ParticipantDto> participants
    ) {
        public static InboxItemDto from(MessagingService.ThreadInboxItemView view) {
            return new InboxItemDto(
                    view.id(),
                    view.channelType(),
                    view.subject(),
                    view.status(),
                    view.referenceType(),
                    view.referenceId(),
                    view.lastMessagePreview(),
                    view.unread(),
                    view.archived(),
                    view.lastMessageAt(),
                    view.createdAt(),
                    view.participants().stream().map(ParticipantDto::from).toList()
            );
        }
    }

    public record DetailDto(
            UUID id,
            ChannelType channelType,
            String subject,
            ThreadStatus status,
            String referenceType,
            UUID referenceId,
            Instant lastMessageAt,
            Instant createdAt,
            List<ParticipantDto> participants,
            List<MessageDto> messages
    ) {
        public static DetailDto from(MessagingService.ThreadDetailView view) {
            return new DetailDto(
                    view.id(),
                    view.channelType(),
                    view.subject(),
                    view.status(),
                    view.referenceType(),
                    view.referenceId(),
                    view.lastMessageAt(),
                    view.createdAt(),
                    view.participants().stream().map(ParticipantDto::from).toList(),
                    view.messages().stream().map(MessageDto::from).toList()
            );
        }
    }

    public record UnreadCountDto(long unreadCount) {}

    public record ChatChannelDto(String code, boolean staffOnly) {
        public static ChatChannelDto from(ChatChannel channel) {
            return new ChatChannelDto(channel.name(), channel.isStaffOnly());
        }
    }

    public record EphemeralChatDto(
            UUID id,
            String channel,
            UUID senderUserId,
            String senderNickname,
            boolean staff,
            String content,
            Instant sentAt
    ) {
        public static EphemeralChatDto from(ChatChannelService.EphemeralChatMessage msg) {
            return new EphemeralChatDto(
                    msg.id(),
                    msg.channel().name(),
                    msg.senderUserId(),
                    msg.senderNickname(),
                    msg.staff(),
                    msg.content(),
                    msg.sentAt()
            );
        }
    }
}