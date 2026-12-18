package io.github.herrcht.apps.messaging.web;

import io.github.herrcht.apps.messaging.service.ChatChannelService;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.ChatChannelDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatChannelController {

    private final ChatChannelService chatChannelService;
    private final MessagingPrincipalResolver principalResolver;

    @GetMapping("/channels")
    public ResponseEntity<List<ChatChannelDto>> listChannels(Authentication authentication) {
        principalResolver.requireUserId(authentication);
        boolean isStaff = principalResolver.hasAuthority(authentication, "CHAT_STAFF_ACCESS");
        List<ChatChannelDto> channels = chatChannelService.listAccessibleChannels(isStaff).stream()
                .map(ChatChannelDto::from)
                .toList();
        return ResponseEntity.ok(channels);
    }
}