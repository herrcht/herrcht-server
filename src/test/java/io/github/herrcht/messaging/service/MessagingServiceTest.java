package io.github.herrcht.messaging.service;

import io.github.herrcht.messaging.UserIdentityLookup;
import io.github.herrcht.messaging.domain.*;
import io.github.herrcht.messaging.exception.MessagingDomainException;
import io.github.herrcht.messaging.repository.MessageRepository;
import io.github.herrcht.messaging.repository.MessageThreadParticipantRepository;
import io.github.herrcht.messaging.repository.MessageThreadRepository;
import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.shared.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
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
                serverProperties
        );
    }

    @Test
    @DisplayName("Should create direct thread with two participants and initial message")
    void shouldCreateDirectThread() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();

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
    @DisplayName("Should send closed system notification that rejects player replies")
    void shouldSendClosedSystemNotificationAndRejectReply() {
        UUID targetId = UUID.randomUUID();
        when(userLookup.findById(targetId))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(targetId, "PlayerOne")));
        when(threadRepository.save(any(MessageThread.class))).thenAnswer(inv -> inv.getArgument(0));
        when(participantRepository.save(any(MessageThreadParticipant.class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        MessageThread systemThread = messagingService.sendSystemNotification(
                targetId, "Official Warning", "Please follow the code of conduct.", "SANCTION", UUID.randomUUID()
        );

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