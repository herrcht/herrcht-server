package io.github.herrcht.apps.messaging.service;

import io.github.herrcht.apps.messaging.domain.ChatChannel;
import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.moderation.ModerationEnforcementPort;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatChannelServiceTest {

    @Mock
    private ModerationEnforcementPort moderationEnforcementPort;

    private ServerProperties serverProperties;
    private ChatChannelService service;

    @BeforeEach
    void setUp() {
        serverProperties = new ServerProperties();
        serverProperties.getMessaging().getChat().setEnabled(true);
        serverProperties.getMessaging().getChat().setMaxMessageLength(500);
        serverProperties.getMessaging().getChat().setLogMessages(true);
        service = new ChatChannelService(serverProperties, moderationEnforcementPort);
    }

    @Test
    void listAccessibleChannels_filtersStaffOnlyWhenNotStaff() {
        List<ChatChannel> userChannels = service.listAccessibleChannels(false);
        List<ChatChannel> staffChannels = service.listAccessibleChannels(true);

        assertThat(userChannels).noneMatch(ChatChannel::isStaffOnly);
        assertThat(staffChannels).containsAll(userChannels);
        assertThat(staffChannels).anyMatch(ChatChannel::isStaffOnly);
    }

    @Test
    void validateChannelAccess_throwsWhenChatDisabled() {
        serverProperties.getMessaging().getChat().setEnabled(false);

        assertThatThrownBy(() -> service.validateChannelAccess("global", false))
                .isInstanceOf(MessagingDomainException.class)
                .extracting(ex -> ((MessagingDomainException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CHAT_DISABLED);
    }

    @Test
    void validateChannelAccess_throwsForbiddenForStaffChannelWhenNotStaff() {
        UUID userId = UUID.randomUUID();

        assertThatThrownBy(() -> service.validateChannelAccess(userId, "staff", false))
                .isInstanceOf(MessagingDomainException.class)
                .extracting(ex -> ((MessagingDomainException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CHAT_CHANNEL_FORBIDDEN);
    }

    @Test
    void prepareAndLogMessage_blocksMutedUser() {
        UUID userId = UUID.randomUUID();
        when(moderationEnforcementPort.findActiveChatMute(userId))
                .thenReturn(Optional.of(new ModerationEnforcementPort.ActiveRestriction(
                        UUID.randomUUID(),
                        "CHAT_MUTE",
                        "spam",
                        Instant.now().plusSeconds(600)
                )));

        assertThatThrownBy(() -> service.prepareAndLogMessage(userId, "alice", false, "global", "oi"))
                .isInstanceOf(MessagingDomainException.class)
                .extracting(ex -> ((MessagingDomainException) ex).getErrorCode())
                .isEqualTo(ErrorCode.USER_MUTED);
    }

    @Test
    void prepareAndLogMessage_trimsAndSanitizesContent() {
        UUID userId = UUID.randomUUID();
        when(moderationEnforcementPort.findActiveChatMute(userId)).thenReturn(Optional.empty());

        var msg = service.prepareAndLogMessage(userId, "alice", false, "global", "  ola mundo\n  ");

        assertThat(msg.senderUserId()).isEqualTo(userId);
        assertThat(msg.content()).isEqualTo("ola mundo");
        assertThat(msg.id()).isNotNull();
    }

    @Test
    void prepareAndLogMessage_rejectsBlankOrTooLongMessage() {
        UUID userId = UUID.randomUUID();

        assertThatThrownBy(() -> service.prepareAndLogMessage(userId, "alice", false, "global", "   "))
                .isInstanceOf(IllegalArgumentException.class);

        String tooLong = "a".repeat(501);
        assertThatThrownBy(() -> service.prepareAndLogMessage(userId, "alice", false, "global", tooLong))
                .isInstanceOf(IllegalArgumentException.class);
    }
}