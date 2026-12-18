package io.github.herrcht.apps.messaging.service;

import io.github.herrcht.apps.messaging.domain.*;
import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.messaging.repository.MessageRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadParticipantRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadRepository;
import io.github.herrcht.apps.moderation.ModerationEnforcementPort;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.integration.SystemNotificationPort;
import io.github.herrcht.apps.shared.integration.SystemNotificationRequestedEvent;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class MessagingService implements SystemNotificationPort {

    private final MessageThreadRepository threadRepository;
    private final MessageThreadParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final UserIdentityLookup userLookup;
    private final ServerProperties serverProperties;
    private final ModerationEnforcementPort moderationEnforcementPort;

    // =========================================================================
    // DIRETO (JOGADOR <-> JOGADOR)
    // =========================================================================

    @Transactional
    public ThreadDetailView createDirectThread(
            UUID senderUserId,
            String recipientNickname,
            String rawSubject,
            String rawBody
    ) {
        String subject = sanitizeAndValidateSubject(rawSubject);
        String body = sanitizeAndValidateBody(rawBody);

        UserIdentityLookup.UserSummary recipient = userLookup.findByNickname(recipientNickname)
                .orElseThrow(() -> {
                    log.warn("Messaging audit [DIRECT_THREAD_REJECTED]: senderId={}, recipientNickname=\"{}\", reason=RECIPIENT_NOT_FOUND",
                            senderUserId, sanitizeForLog(recipientNickname));
                    return new MessagingDomainException(ErrorCode.MESSAGE_RECIPIENT_NOT_FOUND);
                });

        if (senderUserId.equals(recipient.id())) {
            log.warn("Messaging audit [DIRECT_THREAD_REJECTED]: senderId={}, reason=SELF_MESSAGE_FORBIDDEN",
                    senderUserId);
            throw new MessagingDomainException(ErrorCode.SELF_MESSAGE_FORBIDDEN);
        }

        moderationEnforcementPort.findActiveChatMute(senderUserId).ifPresent(mute -> {
            log.warn("Messaging audit [DIRECT_THREAD_BLOCKED_MUTED]: senderId={}, recipientId={}, restrictionType={}",
                    senderUserId, recipient.id(), mute.type());
            throw new MessagingDomainException(ErrorCode.USER_MUTED,
                    "You are currently muted (" + mute.type() + "). Reason: " + mute.reason());
        });

        Instant now = Instant.now();
        MessageThread thread = threadRepository.save(new MessageThread(
                UUID.randomUUID(),
                ChannelType.DIRECT,
                subject,
                ThreadStatus.OPEN,
                null,
                null,
                senderUserId,
                now
        ));

        participantRepository.save(new MessageThreadParticipant(
                UUID.randomUUID(), thread, senderUserId, ParticipantRole.PLAYER, now, now
        ));
        participantRepository.save(new MessageThreadParticipant(
                UUID.randomUUID(), thread, recipient.id(), ParticipantRole.PLAYER, null, now
        ));

        Message firstMessage = messageRepository.save(new Message(
                UUID.randomUUID(), thread, senderUserId, SenderType.PLAYER, body, now
        ));

        log.info("Messaging audit [DIRECT_THREAD_CREATED]: threadId={}, messageId={}, senderId={}, recipientId={}",
                thread.getId(), firstMessage.getId(), senderUserId, recipient.id());

        return buildDetailView(thread, List.of(firstMessage));
    }

    // =========================================================================
    // SISTEMA (NOTIFICAÇÕES UNILATERAIS)
    // =========================================================================

    @Override
    @Transactional
    public UUID sendSystemNotification(
            UUID targetUserId,
            String rawSubject,
            String rawBody,
            String referenceType,
            UUID referenceId
    ) {
        String subject = sanitizeAndValidateSubject(rawSubject);
        String body = sanitizeAndValidateBody(rawBody);

        if (userLookup.findById(targetUserId).isEmpty()) {
            log.warn("Messaging audit [SYSTEM_NOTIFICATION_REJECTED]: targetUserId={}, referenceType={}, referenceId={}, reason=RECIPIENT_NOT_FOUND",
                    targetUserId, referenceType, referenceId);
            throw new MessagingDomainException(ErrorCode.MESSAGE_RECIPIENT_NOT_FOUND);
        }

        Instant now = Instant.now();
        MessageThread thread = threadRepository.save(new MessageThread(
                UUID.randomUUID(),
                ChannelType.SYSTEM,
                subject,
                ThreadStatus.CLOSED,
                referenceType,
                referenceId,
                null,
                now
        ));

        participantRepository.save(new MessageThreadParticipant(
                UUID.randomUUID(), thread, targetUserId, ParticipantRole.SYSTEM_TARGET, null, now
        ));

        Message savedMessage = messageRepository.save(new Message(
                UUID.randomUUID(), thread, null, SenderType.SYSTEM, body, now
        ));

        log.info("Messaging audit [SYSTEM_NOTIFICATION_SENT]: threadId={}, messageId={}, targetUserId={}, referenceType={}, referenceId={}",
                thread.getId(), savedMessage.getId(), targetUserId, referenceType, referenceId);

        return thread.getId();
    }

    @Override
    @Transactional
    public int broadcastSystemNotification(
            UUID actorUserId,
            String targetRoleCode,
            String rawSubject,
            String rawBody
    ) {
        String subject = sanitizeAndValidateSubject(rawSubject);
        String body = sanitizeAndValidateBody(rawBody);

        boolean filterByRole = targetRoleCode != null && !targetRoleCode.isBlank();
        List<UUID> recipients = filterByRole
                ? userLookup.findAllUserIdsByRoleCode(targetRoleCode)
                : userLookup.findAllNonStaffUserIds();

        Instant now = Instant.now();
        int deliveredCount = 0;

        for (UUID recipientId : recipients) {
            if (recipientId.equals(actorUserId)) {
                continue;
            }
            MessageThread thread = threadRepository.save(new MessageThread(
                    UUID.randomUUID(),
                    ChannelType.SYSTEM,
                    subject,
                    ThreadStatus.CLOSED,
                    "BROADCAST",
                    null,
                    actorUserId,
                    now
            ));

            participantRepository.save(new MessageThreadParticipant(
                    UUID.randomUUID(), thread, recipientId, ParticipantRole.SYSTEM_TARGET, null, now
            ));

            messageRepository.save(new Message(
                    UUID.randomUUID(), thread, null, SenderType.SYSTEM, body, now
            ));
            deliveredCount++;
        }

        log.info("Messaging audit [SYSTEM_BROADCAST_SENT]: actorUserId={}, targetRole={}, recipientCount={}",
                actorUserId, filterByRole ? sanitizeForLog(targetRoleCode.trim().toUpperCase(Locale.ROOT)) : "ALL_NON_STAFF", deliveredCount);

        return deliveredCount;
    }

    // =========================================================================
    // APELAÇÕES DE MODERAÇÃO (JOGADOR <-> EQUIPE DE MODERAÇÃO)
    // =========================================================================

    @Transactional
    public ThreadDetailView openModerationAppeal(
            UUID playerUserId,
            UUID sanctionId,
            String rawSubject,
            String rawBody
    ) {
        String subject = sanitizeAndValidateSubject(rawSubject);
        String body = sanitizeAndValidateBody(rawBody);

        // 1. Filtro por ausência, inexistência ou posse da sanção via ModerationEnforcementPort
        if (sanctionId == null || !moderationEnforcementPort.isSanctionOwnedByUser(sanctionId, playerUserId)) {
            log.warn("Messaging audit [MODERATION_APPEAL_DENIED]: playerId={}, sanctionId={}, reason=INVALID_OR_UNOWNED_SANCTION",
                    playerUserId, sanctionId);
            throw new MessagingDomainException(
                    ErrorCode.MESSAGE_THREAD_ACCESS_DENIED,
                    "Sanction not found or does not belong to the authenticated player."
            );
        }

        // 2. Filtro por duplicação: busca exclusivamente no canal MODERATION_APPEAL
        Optional<MessageThread> existingAppeal = threadRepository
                .findByChannelTypeAndReferenceTypeAndReferenceId(
                        ChannelType.MODERATION_APPEAL,
                        "SANCTION",
                        sanctionId
                );

        if (existingAppeal.isPresent()) {
            MessageThread thread = existingAppeal.get();
            // Caso o jogador tenha ocultado a thread anteriormente, reexibe antes de responder
            participantRepository.findByThreadIdAndUserId(thread.getId(), playerUserId)
                    .ifPresent(p -> {
                        if (p.getDeletedAt() != null) {
                            p.setDeletedAt(null);
                            participantRepository.save(p);
                        }
                    });
            log.info("Messaging audit [MODERATION_APPEAL_CONTINUED]: threadId={}, playerId={}, sanctionId={}",
                    thread.getId(), playerUserId, sanctionId);
            return replyToThread(playerUserId, thread.getId(), body);
        }

        // 3. Criação da thread única de apelação + vínculo na sanção
        try {
            Instant now = Instant.now();
            UUID threadId = UUID.randomUUID();

            MessageThread thread = threadRepository.saveAndFlush(new MessageThread(
                    threadId,
                    ChannelType.MODERATION_APPEAL,
                    subject,
                    ThreadStatus.OPEN,
                    "SANCTION",
                    sanctionId,
                    playerUserId,
                    now
            ));

            // Valida e anexa o appealThreadId na ModerationSanction (mesma transação)
            moderationEnforcementPort.validateAndAttachAppeal(playerUserId, sanctionId, thread.getId());

            participantRepository.save(new MessageThreadParticipant(
                    UUID.randomUUID(), thread, playerUserId, ParticipantRole.PLAYER, now, now
            ));

            Message firstMessage = messageRepository.save(new Message(
                    UUID.randomUUID(), thread, playerUserId, SenderType.PLAYER, body, now
            ));

            log.info("Messaging audit [MODERATION_APPEAL_OPENED]: threadId={}, messageId={}, playerId={}, sanctionId={}",
                    thread.getId(), firstMessage.getId(), playerUserId, sanctionId);

            return buildDetailView(thread, List.of(firstMessage));
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            MessageThread concurrentThread = threadRepository
                    .findByChannelTypeAndReferenceTypeAndReferenceId(
                            ChannelType.MODERATION_APPEAL,
                            "SANCTION",
                            sanctionId
                    )
                    .orElseThrow(() -> ex);
            return replyToThread(playerUserId, concurrentThread.getId(), body);
        }
    }

    @Transactional(readOnly = true)
    public Page<ThreadInboxItemView> listModerationAppeals(ThreadStatus status, Pageable pageable) {
        Page<MessageThread> page = (status != null)
                ? threadRepository.findAllByChannelTypeAndStatusOrderByLastMessageAtDesc(ChannelType.MODERATION_APPEAL, status, pageable)
                : threadRepository.findAllByChannelTypeOrderByLastMessageAtDesc(ChannelType.MODERATION_APPEAL, pageable);

        return page.map(thread -> {
            List<MessageThreadParticipant> participants = participantRepository.findAllByThreadId(thread.getId());
            Map<UUID, UserIdentityLookup.UserSummary> users = userLookup.findAllByIds(
                    participants.stream().map(MessageThreadParticipant::getUserId).toList()
            );
            String preview = messageRepository.findTopByThreadIdOrderByCreatedAtDesc(thread.getId())
                    .map(m -> abbreviate(m.getBody(), 120))
                    .orElse("");

            List<ParticipantView> participantViews = participants.stream()
                    .map(p -> new ParticipantView(
                            p.getUserId(),
                            users.getOrDefault(p.getUserId(), new UserIdentityLookup.UserSummary(p.getUserId(), "Unknown")).nickname(),
                            p.getRole()
                    ))
                    .toList();

            return new ThreadInboxItemView(
                    thread.getId(),
                    thread.getChannelType(),
                    thread.getSubject(),
                    thread.getStatus(),
                    thread.getReferenceType(),
                    thread.getReferenceId(),
                    preview,
                    false,
                    false,
                    thread.getLastMessageAt(),
                    thread.getCreatedAt(),
                    participantViews
            );
        });
    }

    @Transactional
    public MessageView replyAsModerator(UUID moderatorUserId, UUID threadId, String rawBody) {
        String body = sanitizeAndValidateBody(rawBody);
        MessageThread thread = threadRepository.findById(threadId)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.MESSAGE_THREAD_NOT_FOUND));

        if (thread.getChannelType() != ChannelType.MODERATION_APPEAL) {
            log.warn("Messaging audit [MODERATION_REPLY_DENIED]: moderatorId={}, threadId={}, reason=INVALID_CHANNEL",
                    moderatorUserId, threadId);
            throw new MessagingDomainException(ErrorCode.MESSAGE_THREAD_ACCESS_DENIED);
        }
        if (thread.getStatus() == ThreadStatus.CLOSED) {
            log.warn("Messaging audit [MODERATION_REPLY_DENIED]: moderatorId={}, threadId={}, reason=THREAD_CLOSED",
                    moderatorUserId, threadId);
            throw new MessagingDomainException(ErrorCode.MESSAGE_THREAD_CLOSED);
        }

        Instant now = Instant.now();
        MessageThreadParticipant modParticipant = participantRepository.findByThreadIdAndUserId(threadId, moderatorUserId)
                .orElseGet(() -> participantRepository.save(new MessageThreadParticipant(
                        UUID.randomUUID(), thread, moderatorUserId, ParticipantRole.MODERATOR, now, now
                )));
        modParticipant.setLastReadAt(now);
        modParticipant.setDeletedAt(null);
        participantRepository.save(modParticipant);

        // Reexibe a thread caso o jogador tenha arquivado ou ocultado
        for (MessageThreadParticipant participant : participantRepository.findAllByThreadId(threadId)) {
            if (participant.getDeletedAt() != null) {
                participant.setDeletedAt(null);
                participantRepository.save(participant);
            }
        }

        Message saved = messageRepository.save(new Message(
                UUID.randomUUID(), thread, moderatorUserId, SenderType.MODERATOR, body, now
        ));
        thread.setLastMessageAt(now);
        threadRepository.save(thread);

        log.info("Messaging audit [MODERATION_APPEAL_REPLIED]: threadId={}, messageId={}, moderatorId={}",
                threadId, saved.getId(), moderatorUserId);

        String modNickname = userLookup.findById(moderatorUserId)
                .map(UserIdentityLookup.UserSummary::nickname)
                .orElse("Moderator");

        return new MessageView(saved.getId(), moderatorUserId, modNickname, saved.getSenderType(), saved.getBody(), saved.getCreatedAt());
    }

    @Transactional
    public void closeAppealThread(UUID moderatorUserId, UUID threadId) {
        MessageThread thread = threadRepository.findById(threadId)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.MESSAGE_THREAD_NOT_FOUND));

        if (thread.getChannelType() != ChannelType.MODERATION_APPEAL) {
            log.warn("Messaging audit [MODERATION_CLOSE_DENIED]: moderatorId={}, threadId={}, reason=INVALID_CHANNEL",
                    moderatorUserId, threadId);
            throw new MessagingDomainException(ErrorCode.MESSAGE_THREAD_ACCESS_DENIED);
        }

        if (thread.getStatus() != ThreadStatus.CLOSED) {
            thread.setStatus(ThreadStatus.CLOSED);
            threadRepository.save(thread);
            log.info("Messaging audit [MODERATION_APPEAL_CLOSED]: threadId={}, moderatorId={}",
                    threadId, moderatorUserId);
        }
    }

    // =========================================================================
    // OPERAÇÕES DO PARTICIPANTE (INBOX, LEITURA, RESPOSTA, ARQUIVO, EXCLUSÃO)
    // =========================================================================

    @org.springframework.context.event.EventListener
    @Transactional
    public void onSystemNotificationRequested(SystemNotificationRequestedEvent event) {
        sendSystemNotification(
                event.targetUserId(),
                event.subject(),
                event.body(),
                event.referenceType(),
                event.referenceId()
        );
    }

    @Transactional(readOnly = true)
    public Page<ThreadInboxItemView> listInbox(
            UUID userId,
            boolean archived,
            ChannelType channelType,
            Pageable pageable
    ) {
        Page<MessageThreadParticipant> page = participantRepository.findInboxByUser(userId, archived, channelType, pageable);
        return page.map(participant -> {
            MessageThread thread = participant.getThread();
            List<MessageThreadParticipant> allParticipants = participantRepository.findAllByThreadId(thread.getId());
            Map<UUID, UserIdentityLookup.UserSummary> users = userLookup.findAllByIds(
                    allParticipants.stream().map(MessageThreadParticipant::getUserId).toList()
            );

            String preview = messageRepository.findTopByThreadIdOrderByCreatedAtDesc(thread.getId())
                    .map(m -> abbreviate(m.getBody(), 120))
                    .orElse("");

            List<ParticipantView> participantViews = allParticipants.stream()
                    .map(p -> new ParticipantView(
                            p.getUserId(),
                            users.getOrDefault(p.getUserId(), new UserIdentityLookup.UserSummary(p.getUserId(), "Unknown")).nickname(),
                            p.getRole()
                    ))
                    .toList();

            return new ThreadInboxItemView(
                    thread.getId(),
                    thread.getChannelType(),
                    thread.getSubject(),
                    thread.getStatus(),
                    thread.getReferenceType(),
                    thread.getReferenceId(),
                    preview,
                    participant.isUnread(),
                    participant.isArchived(),
                    thread.getLastMessageAt(),
                    thread.getCreatedAt(),
                    participantViews
            );
        });
    }

    @Transactional(readOnly = true)
    public long countUnreadThreads(UUID userId) {
        return participantRepository.countUnreadByUserId(userId);
    }

    @Transactional
    public ThreadDetailView openAndMarkRead(UUID userId, UUID threadId, boolean isModeratorViewer, Pageable messagesPageable) {
        MessageThread thread = threadRepository.findById(threadId)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.MESSAGE_THREAD_NOT_FOUND));

        Optional<MessageThreadParticipant> participantOpt = participantRepository.findByThreadIdAndUserId(threadId, userId);

        if (participantOpt.isPresent()) {
            MessageThreadParticipant participant = participantOpt.get();
            if (participant.getDeletedAt() != null && !(isModeratorViewer && thread.getChannelType() == ChannelType.MODERATION_APPEAL)) {
                throw new MessagingDomainException(ErrorCode.MESSAGE_THREAD_NOT_FOUND);
            }
            participant.setLastReadAt(Instant.now());
            participantRepository.save(participant);
        } else if (!(isModeratorViewer && thread.getChannelType() == ChannelType.MODERATION_APPEAL)) {
            log.warn("Messaging audit [THREAD_ACCESS_DENIED]: userId={}, threadId={}", userId, threadId);
            throw new MessagingDomainException(ErrorCode.MESSAGE_THREAD_ACCESS_DENIED);
        }

        List<Message> messages = messageRepository.findAllByThreadIdOrderByCreatedAtAsc(threadId, messagesPageable).getContent();
        return buildDetailView(thread, messages);
    }

    @Transactional
    public ThreadDetailView replyToThread(UUID userId, UUID threadId, String rawBody) {
        String body = sanitizeAndValidateBody(rawBody);
        MessageThread thread = threadRepository.findById(threadId)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.MESSAGE_THREAD_NOT_FOUND));

        MessageThreadParticipant senderParticipant = participantRepository.findByThreadIdAndUserId(threadId, userId)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> {
                    log.warn("Messaging audit [THREAD_REPLY_DENIED]: userId={}, threadId={}, reason=NOT_PARTICIPANT", userId, threadId);
                    return new MessagingDomainException(ErrorCode.MESSAGE_THREAD_ACCESS_DENIED);
                });

        if (thread.getStatus() == ThreadStatus.CLOSED) {
            log.warn("Messaging audit [THREAD_REPLY_DENIED]: userId={}, threadId={}, reason=THREAD_CLOSED", userId, threadId);
            throw new MessagingDomainException(ErrorCode.MESSAGE_THREAD_CLOSED);
        }

        Instant now = Instant.now();
        SenderType senderType = senderParticipant.getRole() == ParticipantRole.MODERATOR
                ? SenderType.MODERATOR
                : SenderType.PLAYER;

        // Jogador silenciado ainda pode se defender dentro do canal MODERATION_APPEAL
        if (thread.getChannelType() != ChannelType.MODERATION_APPEAL) {
            moderationEnforcementPort.findActiveChatMute(userId).ifPresent(mute -> {
                log.warn("Messaging audit [THREAD_REPLY_BLOCKED_MUTED]: userId={}, threadId={}, channelType={}, restrictionType={}",
                        userId, threadId, thread.getChannelType(), mute.type());
                throw new MessagingDomainException(
                        ErrorCode.USER_MUTED,
                        "You are currently muted (" + mute.type() + "). Reason: " + mute.reason()
                );
            });
        }

        Message savedMessage = messageRepository.save(new Message(
                UUID.randomUUID(), thread, userId, senderType, body, now
        ));

        thread.setLastMessageAt(now);
        threadRepository.save(thread);

        senderParticipant.setLastReadAt(now);
        senderParticipant.setArchived(false);
        participantRepository.save(senderParticipant);

        // Restaura visibilidade para destinatários que haviam ocultado/excluído anteriormente
        for (MessageThreadParticipant p : participantRepository.findAllByThreadId(threadId)) {
            if (!p.getUserId().equals(userId) && p.getDeletedAt() != null) {
                p.setDeletedAt(null);
                participantRepository.save(p);
            }
        }

        log.info("Messaging audit [THREAD_REPLIED]: threadId={}, messageId={}, userId={}, channelType={}",
                threadId, savedMessage.getId(), userId, thread.getChannelType());

        List<Message> allMessages = messageRepository.findAllByThreadIdOrderByCreatedAtAsc(threadId, Pageable.unpaged()).getContent();
        return buildDetailView(thread, allMessages);
    }

    @Transactional
    public void setArchived(UUID userId, UUID threadId, boolean archived) {
        MessageThreadParticipant participant = participantRepository.findByThreadIdAndUserId(threadId, userId)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.MESSAGE_THREAD_NOT_FOUND));

        participant.setArchived(archived);
        participantRepository.save(participant);
        log.info("Messaging audit [THREAD_ARCHIVE_UPDATED]: threadId={}, userId={}, archived={}",
                threadId, userId, archived);
    }

    @Transactional
    public void hideThreadForUser(UUID userId, UUID threadId) {
        MessageThreadParticipant participant = participantRepository.findByThreadIdAndUserId(threadId, userId)
                .filter(p -> p.getDeletedAt() == null)
                .orElseThrow(() -> new MessagingDomainException(ErrorCode.MESSAGE_THREAD_NOT_FOUND));

        participant.setDeletedAt(Instant.now());
        participantRepository.save(participant);
        log.info("Messaging audit [THREAD_HIDDEN]: threadId={}, userId={}", threadId, userId);
    }


    // =========================================================================
    // HELPERS
    // =========================================================================

    private ThreadDetailView buildDetailView(MessageThread thread, List<Message> messages) {
        List<MessageThreadParticipant> participants = participantRepository.findAllByThreadId(thread.getId());
        Set<UUID> userIds = new HashSet<>();
        participants.forEach(p -> userIds.add(p.getUserId()));
        messages.forEach(m -> {
            if (m.getSenderUserId() != null) {
                userIds.add(m.getSenderUserId());
            }
        });

        Map<UUID, UserIdentityLookup.UserSummary> users = userLookup.findAllByIds(userIds);

        List<ParticipantView> participantViews = participants.stream()
                .map(p -> new ParticipantView(
                        p.getUserId(),
                        users.getOrDefault(p.getUserId(), new UserIdentityLookup.UserSummary(p.getUserId(), "Unknown")).nickname(),
                        p.getRole()
                ))
                .toList();

        List<MessageView> messageViews = messages.stream()
                .map(m -> {
                    String senderNick = m.getSenderType() == SenderType.SYSTEM
                            ? "SYSTEM"
                            : users.getOrDefault(m.getSenderUserId(), new UserIdentityLookup.UserSummary(m.getSenderUserId(), "Unknown")).nickname();
                    return new MessageView(
                            m.getId(),
                            m.getSenderUserId(),
                            senderNick,
                            m.getSenderType(),
                            m.getBody(),
                            m.getCreatedAt()
                    );
                })
                .toList();

        return new ThreadDetailView(
                thread.getId(),
                thread.getChannelType(),
                thread.getSubject(),
                thread.getStatus(),
                thread.getReferenceType(),
                thread.getReferenceId(),
                thread.getLastMessageAt(),
                thread.getCreatedAt(),
                participantViews,
                messageViews
        );
    }

    private String sanitizeAndValidateSubject(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Subject must not be blank.");
        }
        String trimmed = raw.trim();
        int max = serverProperties.getMessaging().getMaxSubjectLength();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException("Subject exceeds maximum length of " + max + " characters.");
        }
        return trimmed;
    }

    private String sanitizeAndValidateBody(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Message body must not be blank.");
        }
        String trimmed = raw.trim();
        int max = serverProperties.getMessaging().getMaxBodyLength();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException("Message body exceeds maximum length of " + max + " characters.");
        }
        return trimmed;
    }

    private String abbreviate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen - 3) + "...";
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}", " ");
    }

    public record ParticipantView(UUID userId, String nickname, ParticipantRole role) {}

    public record MessageView(
            UUID id,
            UUID senderUserId,
            String senderNickname,
            SenderType senderType,
            String body,
            Instant createdAt
    ) {}

    public record ThreadInboxItemView(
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
            List<ParticipantView> participants
    ) {}

    public record ThreadDetailView(
            UUID id,
            ChannelType channelType,
            String subject,
            ThreadStatus status,
            String referenceType,
            UUID referenceId,
            Instant lastMessageAt,
            Instant createdAt,
            List<ParticipantView> participants,
            List<MessageView> messages
    ) {}
}