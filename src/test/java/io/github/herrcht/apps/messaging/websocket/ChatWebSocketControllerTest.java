package io.github.herrcht.apps.messaging.websocket;

import io.github.herrcht.apps.messaging.domain.ChatChannel;
import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.messaging.service.ChatChannelService;
import io.github.herrcht.apps.messaging.web.MessagingPrincipalResolver;
import io.github.herrcht.apps.messaging.web.dto.ChatMessageRequest;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.EphemeralChatDto;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatWebSocketControllerTest {

    @Mock
    private ChatChannelService chatChannelService;
    @Mock
    private UserIdentityLookup userLookup;
    @Mock
    private MessagingPrincipalResolver principalResolver;
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private Authentication authentication;

    @InjectMocks
    private ChatWebSocketController controller;

    @Test
    void handleChatMessage_publishesEphemeralDtoToTopic() {
        UUID userId = UUID.randomUUID();
        UUID msgId = UUID.randomUUID();
        Instant now = Instant.now();

        when(principalResolver.requireUserId(authentication)).thenReturn(userId);
        when(principalResolver.hasAuthority(authentication, "CHAT_STAFF_ACCESS")).thenReturn(false);
        when(userLookup.findById(userId))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(userId, "player1")));
        when(chatChannelService.prepareAndLogMessage(userId, "player1", false, "global", "hello"))
                .thenReturn(new ChatChannelService.EphemeralChatMessage(
                        msgId, ChatChannel.GLOBAL, userId, "player1", false, "hello", now
                ));

        controller.handleChatMessage(authentication, "global", new ChatMessageRequest("hello"));

        verify(messagingTemplate).convertAndSend(
                eq("/topic/chat.GLOBAL"),
                eq(new EphemeralChatDto(msgId, "GLOBAL", userId, "player1", false, "hello", now))
        );
    }

    @Test
    void handleChatMessage_throwsWhenUserNotFound() {
        UUID userId = UUID.randomUUID();
        when(principalResolver.requireUserId(authentication)).thenReturn(userId);
        when(principalResolver.hasAuthority(authentication, "CHAT_STAFF_ACCESS")).thenReturn(false);
        when(userLookup.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                controller.handleChatMessage(authentication, "global", new ChatMessageRequest("hello"))
        )
                .isInstanceOf(MessagingDomainException.class)
                .extracting(ex -> ((MessagingDomainException) ex).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHENTICATED);

        verifyNoInteractions(chatChannelService, messagingTemplate);
    }
}