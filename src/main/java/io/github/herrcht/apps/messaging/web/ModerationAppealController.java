package io.github.herrcht.apps.messaging.web;

import io.github.herrcht.apps.messaging.domain.ThreadStatus;
import io.github.herrcht.apps.messaging.service.MessagingService;
import io.github.herrcht.apps.messaging.web.dto.ReplyThreadRequest;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.InboxItemDto;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.MessageDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/moderation/appeals")
@PreAuthorize("hasAnyAuthority('MODERATION_APPEAL_MANAGE', 'ROLE_ADMIN')")
@RequiredArgsConstructor
public class ModerationAppealController {

    private final MessagingService messagingService;
    private final MessagingPrincipalResolver principalResolver;

    @GetMapping
    public ResponseEntity<Page<InboxItemDto>> listAppeals(
            @RequestParam(required = false) ThreadStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        Page<InboxItemDto> result = messagingService.listModerationAppeals(status, pageable)
                .map(InboxItemDto::from);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/{threadId}/reply")
    public ResponseEntity<MessageDto> replyAppeal(
            Authentication authentication,
            @PathVariable UUID threadId,
            @Valid @RequestBody ReplyThreadRequest request
    ) {
        UUID moderatorId = principalResolver.requireUserId(authentication);
        MessagingService.MessageView reply = messagingService.replyAsModerator(
                moderatorId, threadId, request.body()
        );
        return ResponseEntity.ok(MessageDto.from(reply));
    }

    @PostMapping("/{threadId}/close")
    public ResponseEntity<Void> closeAppeal(
            Authentication authentication,
            @PathVariable UUID threadId
    ) {
        UUID moderatorId = principalResolver.requireUserId(authentication);
        messagingService.closeAppealThread(moderatorId, threadId);
        return ResponseEntity.noContent().build();
    }
}