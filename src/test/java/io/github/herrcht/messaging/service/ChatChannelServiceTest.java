package io.github.herrcht.messaging.service;

import io.github.herrcht.messaging.domain.ChatChannel;
import io.github.herrcht.messaging.exception.MessagingDomainException;
import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.shared.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ChatChannelServiceTest {

    private ServerProperties serverProperties;
    private ChatChannelService chatService;

    @BeforeEach
    void setUp() {
        serverProperties = new ServerProperties();
        serverProperties.sanitize();
        chatService = new ChatChannelService(serverProperties);
    }

    @Test
    @DisplayName("Should list only public channels for regular players and include STAFF for staff members")
    void shouldFilterChannelsByStaffPermission() {
        List<ChatChannel> playerChannels = chatService.listAccessibleChannels(false);
        assertEquals(List.of(ChatChannel.GLOBAL, ChatChannel.TRADE, ChatChannel.HELP), playerChannels);

        List<ChatChannel> staffChannels = chatService.listAccessibleChannels(true);
        assertEquals(List.of(ChatChannel.GLOBAL, ChatChannel.TRADE, ChatChannel.HELP, ChatChannel.STAFF), staffChannels);
    }

    @Test
    @DisplayName("Should deny STAFF channel access when user lacks staff permission")
    void shouldRejectUnauthorizedStaffChannelAccess() {
        MessagingDomainException ex = assertThrows(
                MessagingDomainException.class,
                () -> chatService.validateChannelAccess("STAFF", false)
        );
        assertEquals(ErrorCode.CHAT_CHANNEL_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("Should throw CHAT_CHANNEL_NOT_FOUND for unknown channel code")
    void shouldRejectUnknownChannel() {
        MessagingDomainException ex = assertThrows(
                MessagingDomainException.class,
                () -> chatService.validateChannelAccess("UNKNOWN_ROOM", true)
        );
        assertEquals(ErrorCode.CHAT_CHANNEL_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("Should throw CHAT_DISABLED when chat feature is disabled in properties")
    void shouldRejectWhenChatDisabled() {
        serverProperties.getMessaging().getChat().setEnabled(false);

        assertTrue(chatService.listAccessibleChannels(true).isEmpty());
        MessagingDomainException ex = assertThrows(
                MessagingDomainException.class,
                () -> chatService.validateChannelAccess("GLOBAL", false)
        );
        assertEquals(ErrorCode.CHAT_DISABLED, ex.getErrorCode());
    }

    @Test
    @DisplayName("Should sanitize and build ephemeral message payload")
    void shouldPrepareAndSanitizeEphemeralMessage() {
        UUID userId = UUID.randomUUID();
        ChatChannelService.EphemeralChatMessage msg = chatService.prepareAndLogMessage(
                userId, "Commander", false, "global", "  Hello Sector 7!  "
        );

        assertNotNull(msg.id());
        assertEquals(ChatChannel.GLOBAL, msg.channel());
        assertEquals(userId, msg.senderUserId());
        assertEquals("Commander", msg.senderNickname());
        assertFalse(msg.staff());
        assertEquals("Hello Sector 7!", msg.content());
        assertNotNull(msg.sentAt());
    }

    @Test
    @DisplayName("Should reject blank or oversized chat messages")
    void shouldRejectInvalidMessageLength() {
        UUID userId = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,
                () -> chatService.prepareAndLogMessage(userId, "Cmd", false, "GLOBAL", "   "));

        String oversized = "x".repeat(501);
        assertThrows(IllegalArgumentException.class,
                () -> chatService.prepareAndLogMessage(userId, "Cmd", false, "GLOBAL", oversized));
    }
}