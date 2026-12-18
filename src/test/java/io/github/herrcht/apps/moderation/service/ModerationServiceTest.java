package io.github.herrcht.apps.moderation.service;

import io.github.herrcht.apps.moderation.AccountSessionRevoker;
import io.github.herrcht.apps.moderation.domain.*;
import io.github.herrcht.apps.moderation.exception.ModerationDomainException;
import io.github.herrcht.apps.moderation.repository.ModerationReportRepository;
import io.github.herrcht.apps.moderation.repository.ModerationSanctionRepository;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.integration.SystemNotificationRequestedEvent;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ModerationServiceTest {

    @Mock
    private ModerationReportRepository reportRepository;

    @Mock
    private ModerationSanctionRepository sanctionRepository;

    @Mock
    private UserIdentityLookup userLookup;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private AccountSessionRevoker sessionRevoker;

    private ModerationService moderationService;

    @BeforeEach
    void setUp() {
        moderationService = new ModerationService(
                reportRepository,
                sanctionRepository,
                userLookup,
                eventPublisher,
                sessionRevoker
        );
    }

    @Test
    @DisplayName("Should submit valid report and reject duplicate or self-reports")
    void shouldSubmitReportAndEnforceGuards() {
        UUID reporterId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        when(userLookup.findByNickname("BadActor"))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(targetId, "BadActor")));
        when(userLookup.findByNickname("Reporter"))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(reporterId, "Reporter")));
        when(reportRepository.countByReporterUserIdAndCreatedAtAfter(eq(reporterId), any())).thenReturn(0L);
        when(reportRepository.existsByReporterUserIdAndTargetUserIdAndStatusIn(eq(reporterId), eq(targetId), any()))
                .thenReturn(false);
        when(reportRepository.save(any(ModerationReport.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userLookup.findAllByIds(any())).thenReturn(Map.of(
                reporterId, new UserIdentityLookup.UserSummary(reporterId, "Reporter"),
                targetId, new UserIdentityLookup.UserSummary(targetId, "BadActor")
        ));

        ModerationService.ReportView view = moderationService.submitReport(
                reporterId, "BadActor", ReportCategory.SPAM, ReportSourceType.CHAT_MESSAGE, null, "Flooding global chat"
        );

        assertEquals(ReportStatus.OPEN, view.status());
        assertEquals("BadActor", view.targetNickname());

        // Self-report bloqueado
        ModerationDomainException selfEx = assertThrows(
                ModerationDomainException.class,
                () -> moderationService.submitReport(reporterId, "Reporter", ReportCategory.OTHER, ReportSourceType.OTHER, null, "test")
        );
        assertEquals(ErrorCode.SELF_REPORT_FORBIDDEN, selfEx.getErrorCode());

        // Duplicata aberta bloqueada
        when(reportRepository.existsByReporterUserIdAndTargetUserIdAndStatusIn(eq(reporterId), eq(targetId), any()))
                .thenReturn(true);
        ModerationDomainException dupEx = assertThrows(
                ModerationDomainException.class,
                () -> moderationService.submitReport(reporterId, "BadActor", ReportCategory.SPAM, ReportSourceType.CHAT_MESSAGE, null, "Again")
        );
        assertEquals(ErrorCode.MODERATION_DUPLICATE_REPORT, dupEx.getErrorCode());
    }

    @Test
    @DisplayName("Should issue warning with SYSTEM notification without revoking sessions")
    void shouldIssueWarningWithSystemNotification() {
        UUID modId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        when(userLookup.findByNickname("PilotX"))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(targetId, "PilotX")));
        when(sanctionRepository.save(any(ModerationSanction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userLookup.findAllByIds(any())).thenReturn(Map.of(
                modId, new UserIdentityLookup.UserSummary(modId, "ModOne"),
                targetId, new UserIdentityLookup.UserSummary(targetId, "PilotX")
        ));

        ModerationService.SanctionView view = moderationService.issueSanction(
                modId, "PilotX", SanctionType.WARNING, null, "Respect other players", "First warning", null
        );

        assertEquals(SanctionType.WARNING, view.type());
        assertEquals(SanctionStatus.ACTIVE, view.status());
        assertNull(view.expiresAt());

        verify(eventPublisher).publishEvent(any(SystemNotificationRequestedEvent.class));
        verify(sessionRevoker, never()).revokeAllSessionsForUser(any());
    }

    @Test
    @DisplayName("Should issue temporary ban, send SYSTEM notification, and revoke active sessions")
    void shouldIssueTemporaryBanAndRevokeSessions() {
        UUID modId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        when(userLookup.findByNickname("Exploiter"))
                .thenReturn(Optional.of(new UserIdentityLookup.UserSummary(targetId, "Exploiter")));
        when(sanctionRepository.save(any(ModerationSanction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userLookup.findAllByIds(any())).thenReturn(Map.of(
                modId, new UserIdentityLookup.UserSummary(modId, "ModOne"),
                targetId, new UserIdentityLookup.UserSummary(targetId, "Exploiter")
        ));

        ModerationService.SanctionView view = moderationService.issueSanction(
                modId, "Exploiter", SanctionType.TEMPORARY_BAN, 1440, "Bug abuse", null, null
        );

        assertEquals(SanctionType.TEMPORARY_BAN, view.type());
        assertNotNull(view.expiresAt());
        verify(sessionRevoker).revokeAllSessionsForUser(targetId);
        verify(eventPublisher).publishEvent(any(SystemNotificationRequestedEvent.class));
    }

    @Test
    @DisplayName("Should revoke active sanction and notify target player")
    void shouldRevokeSanctionAndNotify() {
        UUID modId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        UUID sanctionId = UUID.randomUUID();

        ModerationSanction existing = new ModerationSanction(
                sanctionId, targetId, modId, SanctionType.CHAT_MUTE, "Spam", null, null,
                Instant.now().plusSeconds(3600), Instant.now().minusSeconds(60)
        );

        when(sanctionRepository.findById(sanctionId)).thenReturn(Optional.of(existing));
        when(sanctionRepository.save(any(ModerationSanction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userLookup.findAllByIds(any())).thenReturn(Map.of(
                modId, new UserIdentityLookup.UserSummary(modId, "ModOne"),
                targetId, new UserIdentityLookup.UserSummary(targetId, "MutedUser")
        ));

        ModerationService.SanctionView revoked = moderationService.revokeSanction(
                modId, sanctionId, "Appeal accepted"
        );

        assertEquals(SanctionStatus.REVOKED, revoked.status());
        assertEquals("Appeal accepted", revoked.revokeReason());
        verify(eventPublisher).publishEvent(any(SystemNotificationRequestedEvent.class));
    }
}