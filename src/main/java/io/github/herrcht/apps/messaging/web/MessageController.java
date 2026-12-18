package io.github.herrcht.apps.messaging.web;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.messaging.domain.ChannelType;
import io.github.herrcht.apps.messaging.service.MessagingService;
import io.github.herrcht.apps.messaging.web.dto.*;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.DetailDto;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.InboxItemDto;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.UnreadCountDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessagingService messagingService;
    private final MessagingPrincipalResolver principalResolver;

    @GetMapping("/inbox")
    public ResponseEntity<Page<InboxItemDto>> listInbox(
            Authentication authentication,
            @RequestParam(defaultValue = "false") boolean archived,
            @RequestParam(required = false) ChannelType channelType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        Page<InboxItemDto> result = messagingService.listInbox(userId, archived, channelType, pageable)
                .map(InboxItemDto::from);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountDto> countUnread(Authentication authentication) {
        UUID userId = principalResolver.requireUserId(authentication);
        return ResponseEntity.ok(new UnreadCountDto(messagingService.countUnreadThreads(userId)));
    }

    @PostMapping("/direct")
    public ResponseEntity<DetailDto> createDirectThread(
            Authentication authentication,
            @Valid @RequestBody CreateDirectThreadRequest request
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        MessagingService.ThreadDetailView detail = messagingService.createDirectThread(
                userId,
                request.recipientNickname(),
                request.subject(),
                request.body()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(DetailDto.from(detail));
    }

    @PostMapping("/appeals")
    public ResponseEntity<DetailDto> openAppeal(
            Authentication authentication,
            @Valid @RequestBody OpenAppealRequest request
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        MessagingService.ThreadDetailView detail = messagingService.openModerationAppeal(
                userId,
                request.sanctionId(),
                request.subject(),
                request.body()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(DetailDto.from(detail));
    }

    @GetMapping("/{threadId}")
    public ResponseEntity<DetailDto> getThread(
            Authentication authentication,
            @PathVariable UUID threadId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        boolean isMod = principalResolver.hasAuthority(authentication, "MODERATION_APPEAL_MANAGE");
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size)));

        MessagingService.ThreadDetailView detail = messagingService.openAndMarkRead(userId, threadId, isMod, pageable);
        return ResponseEntity.ok(DetailDto.from(detail));
    }

    @PostMapping("/{threadId}/reply")
    public ResponseEntity<DetailDto> replyThread(
            Authentication authentication,
            @PathVariable UUID threadId,
            @Valid @RequestBody ReplyThreadRequest request
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        MessagingService.ThreadDetailView detail = messagingService.replyToThread(userId, threadId, request.body());
        return ResponseEntity.ok(DetailDto.from(detail));
    }

    @PatchMapping("/{threadId}/archive")
    public ResponseEntity<Void> archiveThread(
            Authentication authentication,
            @PathVariable UUID threadId,
            @RequestParam(defaultValue = "true") boolean archived
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        messagingService.setArchived(userId, threadId, archived);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{threadId}")
    public ResponseEntity<Void> deleteThread(
            Authentication authentication,
            @PathVariable UUID threadId
    ) {
        UUID userId = principalResolver.requireUserId(authentication);
        messagingService.hideThreadForUser(userId, threadId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/system/broadcast")
    @PreAuthorize("hasAuthority('MESSAGING_SYSTEM_BROADCAST')")
    public ResponseEntity<SystemBroadcastResponse> broadcastSystemMessage(
            @AuthenticationPrincipal AuthenticatedUser staffUser,
            @Valid @RequestBody SystemBroadcastRequest request
    ) {
        int delivered = messagingService.broadcastSystemNotification(
                staffUser.getId(),
                request.targetRoleCode(),
                request.subject(),
                request.body()
        );
        String scope = (request.targetRoleCode() != null && !request.targetRoleCode().isBlank())
                ? request.targetRoleCode().trim().toUpperCase(java.util.Locale.ROOT)
                : "ALL_NON_STAFF";
        return ResponseEntity.status(HttpStatus.CREATED).body(new SystemBroadcastResponse(scope, delivered));
    }
}