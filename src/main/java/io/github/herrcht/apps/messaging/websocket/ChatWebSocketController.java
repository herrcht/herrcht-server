package io.github.herrcht.apps.messaging.websocket;

import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.messaging.service.ChatChannelService;
import io.github.herrcht.apps.messaging.web.MessagingPrincipalResolver;
import io.github.herrcht.apps.messaging.web.dto.ChatMessageRequest;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.EphemeralChatDto;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.util.UUID;

@Controller
@RequiredArgsConstructor
public class ChatWebSocketController {

    private final ChatChannelService chatChannelService;
    private final UserIdentityLookup userLookup;
    private final MessagingPrincipalResolver principalResolver;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/chat.{channel}")
    public void handleChatMessage(
            Authentication authentication,
            @DestinationVariable String channel,
            @Valid @Payload ChatMessageRequest request
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        boolean isStaff = principalResolver.hasAuthority(authentication, "CHAT_STAFF_ACCESS");

        String nickname = userLookup.findById(userId)
                .map(UserIdentityLookup.UserSummary::nickname)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.UNAUTHENTICATED));

        ChatChannelService.EphemeralChatMessage prepared = chatChannelService.prepareAndLogMessage(
                userId,
                nickname,
                isStaff,
                channel,
                request.content()
        );

        messagingTemplate.convertAndSend(
                "/topic/chat." + prepared.channel().name(),
                EphemeralChatDto.from(prepared)
        );
    }
}