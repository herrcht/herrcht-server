package io.github.herrcht.apps.messaging.service;

import io.github.herrcht.apps.messaging.domain.*;
import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.messaging.repository.MessageRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadParticipantRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadRepository;
import io.github.herrcht.apps.moderation.ModerationEnforcementPort;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessagingServiceTest {

    @Mock
    private MessageThreadRepository threadRepository;

    @Mock
    private MessageThreadParticipantRepository participantRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserIdentityLookup userLookup;

    @Mock
    private ModerationEnforcementPort moderationEnforcementPort;

    private ServerProperties serverProperties;
    private MessagingService messagingService;

    @BeforeEach
    void setUp() {
        serverProperties = new ServerProperties();
        serverProperties.sanitize();
        messagingService = new MessagingService(
                threadRepository,
                participantRepository,
                messageRepository,
                userLookup,
                serverProperties,
                moderationEnforcementPort
        );
    }

    @Test
    @DisplayName("Should create direct thread with two participants and initial message")
    void shouldCreateDirectThread() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(moderationEnforcementPort.findActiveChatMute(senderId)).thenReturn(Optional.empty());
        when(userLookup.findByNickname("TargetPlayer"))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(recipientId, "TargetPlayer")));
        when(userLookup.findAllByIds(any())).thenReturn(Map.of(
                senderId, new UserIdentityLookup.UserSummary(senderId, "SenderPlayer"),
                recipientId, new UserIdentityLookup.UserSummary(recipientId, "TargetPlayer")
        ));
        when(threadRepository.save(any(MessageThread.class))).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any(MessageThreadParticipant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.findAllByThreadId(any())).thenAnswer(inv -> List.of(
                new MessageThreadParticipant(UUID.randomUUID(), mock(MessageThread.class), senderId, ParticipantRole.PLAYER, Instant.now(), Instant.now()),
                new MessageThreadParticipant(UUID.randomUUID(), mock(MessageThread.class), recipientId, ParticipantRole.PLAYER, null, Instant.now())
        ));

        MessagingService.ThreadDetailView detail = messagingService.createDirectThread(
                senderId, "TargetPlayer", "Alliance Proposal", "Let's trade minerals."
        );

        assertEquals(ChannelType.DIRECT, detail.channelType());
        assertEquals("Alliance Proposal", detail.subject());
        assertEquals(ThreadStatus.OPEN, detail.status());
        assertEquals(1, detail.messages().size());
        assertEquals("Let's trade minerals.", detail.messages().getFirst().body());
        verify(participantRepository, times(2)).save(any(MessageThreadParticipant.class));
    }

    @Test
    @DisplayName("Should forbid sending direct message to oneself")
    void shouldRejectSelfMessage() {
        UUID userId = UUID.randomUUID();
        when(userLookup.findByNickname("SelfUser"))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(userId, "SelfUser")));

        MessagingDomainException ex = assertThrows(
                MessagingDomainException.class,
                () -> messagingService.createDirectThread(userId, "SelfUser", "Hi", "Self test")
        );
        assertEquals(ErrorCode.SELF_MESSAGE_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    @DisplayName("Should block direct messages when sender is muted")
    void shouldRejectDirectMessageWhenMuted() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

        when(userLookup.findByNickname("TargetPlayer"))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(recipientId, "TargetPlayer")));
        when(moderationEnforcementPort.findActiveChatMute(senderId)).thenReturn(Optional.of(
                new ModerationEnforcementPort.ActiveRestriction(
                        UUID.randomUUID(), "CHAT_MUTE", "Harassment", Instant.now().plusSeconds(3600)
                )
        ));

        MessagingDomainException ex = assertThrows(
                MessagingDomainException.class,
                () -> messagingService.createDirectThread(senderId, "TargetPlayer", "Hi", "Muted DM")
        );
        assertEquals(ErrorCode.USER_MUTED, ex.getErrorCode());
        verifyNoInteractions(threadRepository);
    }

    @Test
    @DisplayName("Should send closed system notification that rejects player replies")
    void shouldSendClosedSystemNotificationAndRejectReply() {
        UUID targetId = UUID.randomUUID();
        when(userLookup.findById(targetId))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(targetId, "PlayerOne")));
        when(threadRepository.save(any(MessageThread.class))).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any(MessageThreadParticipant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        UUID threadId = messagingService.sendSystemNotification(
                targetId, "Official Warning", "Please follow the code of conduct.", "SANCTION", UUID.randomUUID()
        );

        ArgumentCaptor<MessageThread> threadCaptor = ArgumentCaptor.forClass(MessageThread.class);
        verify(threadRepository).save(threadCaptor.capture());
        MessageThread systemThread = threadCaptor.getValue();

        assertEquals(threadId, systemThread.getId());
        assertEquals(ChannelType.SYSTEM, systemThread.getChannelType());
        assertEquals(ThreadStatus.CLOSED, systemThread.getStatus());

        MessageThreadParticipant participant = new MessageThreadParticipant(
                UUID.randomUUID(), systemThread, targetId, ParticipantRole.SYSTEM_TARGET, null, Instant.now()
        );
        when(threadRepository.findById(systemThread.getId())).thenReturn(Optional.of(systemThread));
        when(participantRepository.findByThreadIdAndUserId(systemThread.getId(), targetId))
                .thenReturn(Optional.of(participant));

        MessagingDomainException replyEx = assertThrows(
                MessagingDomainException.class,
                () -> messagingService.replyToThread(targetId, systemThread.getId(), "Trying to reply")
        );
        assertEquals(ErrorCode.MESSAGE_THREAD_CLOSED, replyEx.getErrorCode());
    }

    @Test
    @DisplayName("Should broadcast system notification to all non-staff users excluding actor")
    void shouldBroadcastSystemNotification() {
        UUID actorId = UUID.randomUUID();
        UUID player1 = UUID.randomUUID();
        UUID player2 = UUID.randomUUID();

        when(userLookup.findAllNonStaffUserIds()).thenReturn(List.of(actorId, player1, player2));
        when(threadRepository.save(any(MessageThread.class))).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any(MessageThreadParticipant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        int delivered = messagingService.broadcastSystemNotification(
                actorId, null, "Server Maintenance", "Restart in 15 minutes."
        );

        assertEquals(2, delivered);
        verify(threadRepository, times(2)).save(any(MessageThread.class));
        verify(messageRepository, times(2)).save(any(Message.class));
    }

    @Test
    @DisplayName("Should allow moderator to reply and close moderation appeal thread")
    void shouldHandleModerationAppealFlow() {
        UUID playerId = UUID.randomUUID();
        UUID modId = UUID.randomUUID();
        UUID sanctionId = UUID.randomUUID();
        Instant now = Instant.now();

        MessageThread appealThread = new MessageThread(
                UUID.randomUUID(), ChannelType.MODERATION_APPEAL, "Appeal Ban", ThreadStatus.OPEN,
                "SANCTION", sanctionId, playerId, now
        );

        when(threadRepository.findById(appealThread.getId())).thenReturn(Optional.of(appealThread));
        when(participantRepository.findByThreadIdAndUserId(appealThread.getId(), modId)).thenReturn(Optional.empty());
        when(participantRepository.save(any(MessageThreadParticipant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userLookup.findById(modId)).thenReturn(Optional.of(new UserIdentityLookup.UserSummary(modId, "ModAlpha")));

        MessagingService.MessageView reply = messagingService.replyAsModerator(
                modId, appealThread.getId(), "We reviewed your appeal and lifted the ban."
        );

        assertEquals(SenderType.MODERATOR, reply.senderType());
        assertEquals("ModAlpha", reply.senderNickname());

        messagingService.closeAppealThread(modId, appealThread.getId());
        assertEquals(ThreadStatus.CLOSED, appealThread.getStatus());
    }
}