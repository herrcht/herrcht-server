package io.github.herrcht.apps.moderation.service;

import io.github.herrcht.apps.moderation.AccountSessionRevoker;
import io.github.herrcht.apps.moderation.ModerationEnforcementPort;
import io.github.herrcht.apps.moderation.domain.*;
import io.github.herrcht.apps.moderation.exception.ModerationDomainException;
import io.github.herrcht.apps.moderation.repository.ModerationReportRepository;
import io.github.herrcht.apps.moderation.repository.ModerationSanctionRepository;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import io.github.herrcht.apps.shared.integration.SystemNotificationRequestedEvent;
import io.github.herrcht.apps.shared.integration.UserIdentityLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModerationService implements ModerationEnforcementPort {

    private static final int MAX_REPORTS_PER_HOUR = 5;
    private static final DateTimeFormatter UTC_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final ModerationReportRepository reportRepository;
    private final ModerationSanctionRepository sanctionRepository;
    private final UserIdentityLookup userLookup;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final AccountSessionRevoker sessionRevoker;

    // =========================================================================
    // ENFORCEMENT (USADO POR LOGIN E CHAT/MESSAGING)
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    public Optional<ActiveRestriction> findActiveBan(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        return sanctionRepository.findEffectiveSanctions(
                        userId,
                        List.of(SanctionType.TEMPORARY_BAN, SanctionType.PERMANENT_BAN),
                        now
                ).stream()
                .findFirst()
                .map(s -> new ActiveRestriction(s.getId(), s.getType().name(), s.getReason(), s.getExpiresAt()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ActiveRestriction> findActiveChatMute(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        return sanctionRepository.findEffectiveSanctions(
                        userId,
                        List.of(SanctionType.CHAT_MUTE, SanctionType.TEMPORARY_BAN, SanctionType.PERMANENT_BAN),
                        now
                ).stream()
                .findFirst()
                .map(s -> new ActiveRestriction(s.getId(), s.getType().name(), s.getReason(), s.getExpiresAt()));
    }

    // =========================================================================
    // DENÚNCIAS (JOGADORES -> MODERAÇÃO)
    // =========================================================================

    @Transactional
    public ReportView submitReport(
            UUID reporterUserId,
            String targetNickname,
            ReportCategory category,
            ReportSourceType sourceType,
            UUID referenceId,
            String rawDescription
    ) {
        String description = sanitizeRequiredText(rawDescription, 2000, "Report description");

        UserIdentityLookup.UserSummary target = userLookup.findByNickname(targetNickname)
                .orElseThrow(() -> {
                    log.warn("Moderation audit [REPORT_REJECTED]: reporterId={}, targetNickname=\"{}\", reason=TARGET_NOT_FOUND",
                            reporterUserId, sanitizeForLog(targetNickname));
                    return new ModerationDomainException(ErrorCode.MESSAGE_RECIPIENT_NOT_FOUND, "Reported player was not found.");
                });

        if (reporterUserId.equals(target.id())) {
            log.warn("Moderation audit [REPORT_REJECTED]: reporterId={}, reason=SELF_REPORT_FORBIDDEN", reporterUserId);
            throw new ModerationDomainException(ErrorCode.SELF_REPORT_FORBIDDEN);
        }

        Instant now = Instant.now();
        long recentReports = reportRepository.countByReporterUserIdAndCreatedAtAfter(
                reporterUserId, now.minus(Duration.ofHours(1))
        );
        if (recentReports >= MAX_REPORTS_PER_HOUR) {
            log.warn("Moderation audit [REPORT_REJECTED]: reporterId={}, targetId={}, recentReports={}, reason=RATE_LIMITED",
                    reporterUserId, target.id(), recentReports);
            throw new ModerationDomainException(ErrorCode.MODERATION_REPORT_RATE_LIMITED);
        }

        boolean hasOpenDuplicate = reportRepository.existsByReporterUserIdAndTargetUserIdAndStatusIn(
                reporterUserId,
                target.id(),
                List.of(ReportStatus.OPEN, ReportStatus.UNDER_REVIEW)
        );
        if (hasOpenDuplicate) {
            log.warn("Moderation audit [REPORT_REJECTED]: reporterId={}, targetId={}, reason=DUPLICATE_OPEN_REPORT",
                    reporterUserId, target.id());
            throw new ModerationDomainException(ErrorCode.MODERATION_DUPLICATE_REPORT);
        }

        ModerationReport saved = reportRepository.save(new ModerationReport(
                UUID.randomUUID(),
                reporterUserId,
                target.id(),
                category,
                sourceType != null ? sourceType : ReportSourceType.OTHER,
                referenceId,
                description,
                now
        ));

        log.info("Moderation audit [REPORT_SUBMITTED]: reportId={}, reporterId={}, targetId={}, category={}, sourceType={}, referenceId={}",
                saved.getId(), reporterUserId, target.id(), category, saved.getSourceType(), referenceId);

        return toReportView(saved);
    }

    @Transactional(readOnly = true)
    public Page<ReportView> listReports(ReportStatus status, UUID targetUserId, Pageable pageable) {
        Page<ModerationReport> page;
        if (targetUserId != null) {
            page = reportRepository.findAllByTargetUserIdOrderByCreatedAtDesc(targetUserId, pageable);
        } else if (status != null) {
            page = reportRepository.findAllByStatusOrderByCreatedAtDesc(status, pageable);
        } else {
            page = reportRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return page.map(this::toReportView);
    }

    @Transactional
    public ReportView reviewReport(
            UUID moderatorUserId,
            UUID reportId,
            ReportStatus nextStatus,
            String rawResolutionNote,
            UUID resultingSanctionId
    ) {
        ModerationReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ModerationDomainException(ErrorCode.MODERATION_REPORT_NOT_FOUND));

        if (report.isClosed()) {
            log.warn("Moderation audit [REPORT_REVIEW_REJECTED]: reportId={}, moderatorId={}, currentStatus={}, reason=ALREADY_CLOSED",
                    reportId, moderatorUserId, report.getStatus());
            throw new ModerationDomainException(ErrorCode.MODERATION_REPORT_ALREADY_CLOSED);
        }

        String note = sanitizeOptionalText(rawResolutionNote, 1000);
        report.setStatus(nextStatus);
        report.setReviewedByUserId(moderatorUserId);
        report.setResolutionNote(note);
        if (resultingSanctionId != null) {
            report.setResultingSanctionId(resultingSanctionId);
        }
        if (nextStatus == ReportStatus.RESOLVED || nextStatus == ReportStatus.DISMISSED) {
            report.setResolvedAt(Instant.now());
        }

        ModerationReport saved = reportRepository.save(report);

        log.info("Moderation audit [REPORT_REVIEWED]: reportId={}, moderatorId={}, targetId={}, status={}, resultingSanctionId={}",
                saved.getId(), moderatorUserId, saved.getTargetUserId(), nextStatus, resultingSanctionId);

        return toReportView(saved);
    }

    // =========================================================================
    // SANÇÕES DISCIPLINARES (MODERAÇÃO -> JOGADORES + MENSAGEM DO SISTEMA)
    // =========================================================================

    @Transactional
    public SanctionView issueSanction(
            UUID moderatorUserId,
            String targetNickname,
            SanctionType type,
            Integer durationMinutes,
            String rawReason,
            String rawInternalNote,
            UUID reportId
    ) {
        String reason = sanitizeRequiredText(rawReason, 1000, "Sanction reason");
        String internalNote = sanitizeOptionalText(rawInternalNote, 1000);

        UserIdentityLookup.UserSummary target = userLookup.findByNickname(targetNickname)
                .orElseThrow(() -> {
                    log.warn("Moderation audit [SANCTION_REJECTED]: moderatorId={}, targetNickname=\"{}\", type={}, reason=TARGET_NOT_FOUND",
                            moderatorUserId, sanitizeForLog(targetNickname), type);
                    return new ModerationDomainException(ErrorCode.MESSAGE_RECIPIENT_NOT_FOUND, "Target player was not found.");
                });

        if (moderatorUserId.equals(target.id())) {
            log.warn("Moderation audit [SANCTION_REJECTED]: moderatorId={}, type={}, reason=SELF_SANCTION_FORBIDDEN",
                    moderatorUserId, type);
            throw new ModerationDomainException(ErrorCode.SELF_SANCTION_FORBIDDEN);
        }

        ModerationReport linkedReport = null;
        if (reportId != null) {
            linkedReport = reportRepository.findById(reportId)
                    .orElseThrow(() -> new ModerationDomainException(ErrorCode.MODERATION_REPORT_NOT_FOUND));
        }

        Instant now = Instant.now();
        Instant expiresAt = resolveExpiration(type, durationMinutes, now);

        ModerationSanction sanction = sanctionRepository.save(new ModerationSanction(
                UUID.randomUUID(),
                target.id(),
                moderatorUserId,
                type,
                reason,
                internalNote,
                reportId,
                expiresAt,
                now
        ));

        // Se vinculada a uma denúncia aberta, conclui a denúncia automaticamente
        if (linkedReport != null && !linkedReport.isClosed()) {
            linkedReport.setStatus(ReportStatus.RESOLVED);
            linkedReport.setReviewedByUserId(moderatorUserId);
            linkedReport.setResultingSanctionId(sanction.getId());
            linkedReport.setResolvedAt(now);
            reportRepository.save(linkedReport);
            log.info("Moderation audit [REPORT_AUTO_RESOLVED]: reportId={}, moderatorId={}, targetId={}, resultingSanctionId={}",
                    linkedReport.getId(), moderatorUserId, target.id(), sanction.getId());
        }

        // Dispara mensagem oficial unilateral (SYSTEM) para o jogador
        sendSanctionSystemNotice(sanction);

        // Derruba sessões ativas imediatamente se for banimento
        if (type.blocksLogin()) {
            sessionRevoker.revokeAllSessionsForUser(target.id());
        }

        log.info("Moderation audit [SANCTION_ISSUED]: sanctionId={}, moderatorId={}, targetId={}, type={}, durationMinutes={}, expiresAt={}, reportId={}, reason=\"{}\"",
                sanction.getId(), moderatorUserId, target.id(), type, durationMinutes, expiresAt, reportId, sanitizeForLog(reason));

        return toSanctionView(sanction);
    }

    @Transactional
    public SanctionView revokeSanction(UUID moderatorUserId, UUID sanctionId, String rawRevokeReason) {
        ModerationSanction sanction = sanctionRepository.findById(sanctionId)
                .orElseThrow(() -> new ModerationDomainException(ErrorCode.MODERATION_SANCTION_NOT_FOUND));

        if (sanction.getStatus() != SanctionStatus.ACTIVE) {
            log.warn("Moderation audit [SANCTION_REVOKE_REJECTED]: sanctionId={}, moderatorId={}, currentStatus={}, reason=SANCTION_NOT_ACTIVE",
                    sanctionId, moderatorUserId, sanction.getStatus());
            throw new ModerationDomainException(ErrorCode.MODERATION_SANCTION_NOT_ACTIVE);
        }

        String revokeReason = sanitizeRequiredText(rawRevokeReason, 500, "Revoke reason");
        Instant now = Instant.now();

        sanction.setStatus(SanctionStatus.REVOKED);
        sanction.setRevokedByUserId(moderatorUserId);
        sanction.setRevokedAt(now);
        sanction.setRevokeReason(revokeReason);

        ModerationSanction saved = sanctionRepository.save(sanction);

        // Notifica o jogador via mensagem oficial do sistema que a sanção foi revogada
        eventPublisher.publishEvent(new SystemNotificationRequestedEvent(
                saved.getTargetUserId(),
                "Moderation Notice: Sanction Revoked",
                "Your previous sanction (" + saved.getType().name() + ") has been revoked by the moderation team.\n\n"
                        + "Reason: " + revokeReason + "\n"
                        + "Sanction Reference: " + saved.getId(),
                "SANCTION",
                saved.getId()
        ));

        log.info("Moderation audit [SANCTION_REVOKED]: sanctionId={}, moderatorId={}, targetId={}, type={}, reason=\"{}\"",
                saved.getId(), moderatorUserId, saved.getTargetUserId(), saved.getType(), sanitizeForLog(revokeReason));

        return toSanctionView(saved);
    }

    @Transactional(readOnly = true)
    public Page<SanctionView> listSanctions(SanctionStatus status, UUID targetUserId, Pageable pageable) {
        Page<ModerationSanction> page;
        if (targetUserId != null) {
            page = sanctionRepository.findAllByTargetUserIdOrderByCreatedAtDesc(targetUserId, pageable);
        } else if (status != null) {
            page = sanctionRepository.findAllByStatusOrderByCreatedAtDesc(status, pageable);
        } else {
            page = sanctionRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return page.map(this::toSanctionView);
    }

    @Transactional(readOnly = true)
    public Page<PlayerSanctionView> listPlayerOwnSanctions(UUID playerUserId, Pageable pageable) {
        return sanctionRepository.findAllByTargetUserIdOrderByCreatedAtDesc(playerUserId, pageable)
                .map(s -> new PlayerSanctionView(
                        s.getId(),
                        s.getType(),
                        s.getStatus(),
                        s.getReason(),
                        s.getAppealThreadId(),
                        s.getExpiresAt(),
                        s.getRevokedAt(),
                        s.getRevokeReason(),
                        s.getCreatedAt()
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSanctionOwnedByUser(UUID sanctionId, UUID userId) {
        if (sanctionId == null || userId == null) {
            return false;
        }
        return sanctionRepository.findById(sanctionId)
                .map(sanction -> sanction.getTargetUserId().equals(userId))
                .orElse(false);
    }

    @Override
    @Transactional
    public void validateAndAttachAppeal(UUID playerUserId, UUID sanctionId, UUID appealThreadId) {
        if (playerUserId == null || sanctionId == null || appealThreadId == null) {
            throw new ModerationDomainException(
                    ErrorCode.MESSAGE_THREAD_ACCESS_DENIED,
                    "Player, sanction, and appeal thread identifiers are required."
            );
        }

        ModerationSanction sanction = sanctionRepository.findById(sanctionId)
                .orElseThrow(() -> {
                    log.warn("Moderation audit [APPEAL_ATTACH_DENIED]: playerUserId={}, sanctionId={}, reason=SANCTION_NOT_FOUND",
                            playerUserId, sanctionId);
                    return new ModerationDomainException(
                            ErrorCode.MESSAGE_THREAD_ACCESS_DENIED,
                            "Sanction not found."
                    );
                });

        if (!sanction.getTargetUserId().equals(playerUserId)) {
            log.warn("Moderation audit [APPEAL_ATTACH_DENIED]: playerUserId={}, sanctionId={}, ownerId={}, reason=NOT_SANCTION_OWNER",
                    playerUserId, sanctionId, sanction.getTargetUserId());
            throw new ModerationDomainException(
                    ErrorCode.MESSAGE_THREAD_ACCESS_DENIED,
                    "Sanction does not belong to the authenticated player."
            );
        }

        if (sanction.getAppealThreadId() != null && !sanction.getAppealThreadId().equals(appealThreadId)) {
            log.warn("Moderation audit [APPEAL_ATTACH_DENIED]: playerUserId={}, sanctionId={}, existingThreadId={}, reason=APPEAL_ALREADY_ATTACHED",
                    playerUserId, sanctionId, sanction.getAppealThreadId());
            throw new ModerationDomainException(
                    ErrorCode.MESSAGE_THREAD_ACCESS_DENIED,
                    "An appeal thread is already attached to this sanction."
            );
        }

        sanction.setAppealThreadId(appealThreadId);
        sanctionRepository.save(sanction);

        log.info("Moderation audit [APPEAL_ATTACHED]: sanctionId={}, playerUserId={}, appealThreadId={}",
                sanctionId, playerUserId, appealThreadId);
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private void sendSanctionSystemNotice(ModerationSanction sanction) {
        String subject = switch (sanction.getType()) {
            case WARNING -> "Official Moderation Warning";
            case CHAT_MUTE -> "Moderation Notice: Chat Restricted";
            case TEMPORARY_BAN -> "Moderation Notice: Account Temporarily Suspended";
            case PERMANENT_BAN -> "Moderation Notice: Account Permanently Banned";
        };

        String durationLine = sanction.getExpiresAt() != null
                ? "Expires at: " + UTC_FORMATTER.format(sanction.getExpiresAt()) + "\n"
                : (sanction.getType() == SanctionType.PERMANENT_BAN ? "Duration: Permanent\n" : "");

        String body = """
                You have received an official moderation action (%s).
                
                Reason: %s
                %sSanction ID: %s
                
                If you believe this action was issued in error, you may open a Moderation Appeal referencing the Sanction ID above.
                """.formatted(
                sanction.getType().name(),
                sanction.getReason(),
                durationLine,
                sanction.getId()
        ).trim();

        eventPublisher.publishEvent(new SystemNotificationRequestedEvent(
                sanction.getTargetUserId(),
                subject,
                body,
                "SANCTION",
                sanction.getId()
        ));
    }

    private Instant resolveExpiration(SanctionType type, Integer durationMinutes, Instant now) {
        return switch (type) {
            case WARNING, PERMANENT_BAN -> null;
            case CHAT_MUTE, TEMPORARY_BAN -> {
                if (durationMinutes == null || durationMinutes <= 0) {
                    throw new ModerationDomainException(ErrorCode.MODERATION_SANCTION_INVALID_DURATION);
                }
                yield now.plus(Duration.ofMinutes(durationMinutes));
            }
        };
    }

    private String sanitizeRequiredText(String raw, int maxLen, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLen) {
            throw new IllegalArgumentException(fieldName + " exceeds maximum length of " + maxLen + " characters.");
        }
        return trimmed;
    }

    private String sanitizeOptionalText(String raw, int maxLen) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLen) {
            throw new IllegalArgumentException("Text exceeds maximum length of " + maxLen + " characters.");
        }
        return trimmed;
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}", " ");
    }

    private ReportView toReportView(ModerationReport report) {
        List<UUID> ids = new ArrayList<>(List.of(report.getReporterUserId(), report.getTargetUserId()));
        if (report.getReviewedByUserId() != null) {
            ids.add(report.getReviewedByUserId());
        }
        Map<UUID, UserIdentityLookup.UserSummary> users = userLookup.findAllByIds(ids);

        return new ReportView(
                report.getId(),
                report.getReporterUserId(),
                nicknameOf(users, report.getReporterUserId()),
                report.getTargetUserId(),
                nicknameOf(users, report.getTargetUserId()),
                report.getCategory(),
                report.getSourceType(),
                report.getReferenceId(),
                report.getDescription(),
                report.getStatus(),
                report.getReviewedByUserId(),
                report.getReviewedByUserId() != null ? nicknameOf(users, report.getReviewedByUserId()) : null,
                report.getResolutionNote(),
                report.getResultingSanctionId(),
                report.getCreatedAt(),
                report.getResolvedAt()
        );
    }

    private SanctionView toSanctionView(ModerationSanction sanction) {
        List<UUID> ids = new ArrayList<>(List.of(sanction.getTargetUserId(), sanction.getIssuedByUserId()));
        if (sanction.getRevokedByUserId() != null) {
            ids.add(sanction.getRevokedByUserId());
        }
        Map<UUID, UserIdentityLookup.UserSummary> users = userLookup.findAllByIds(ids);

        return new SanctionView(
                sanction.getId(),
                sanction.getTargetUserId(),
                nicknameOf(users, sanction.getTargetUserId()),
                sanction.getIssuedByUserId(),
                nicknameOf(users, sanction.getIssuedByUserId()),
                sanction.getType(),
                sanction.getStatus(),
                sanction.getReason(),
                sanction.getInternalNote(),
                sanction.getReportId(),
                sanction.getAppealThreadId(),
                sanction.getExpiresAt(),
                sanction.getRevokedByUserId(),
                sanction.getRevokedByUserId() != null ? nicknameOf(users, sanction.getRevokedByUserId()) : null,
                sanction.getRevokedAt(),
                sanction.getRevokeReason(),
                sanction.getCreatedAt()
        );
    }

    private String nicknameOf(Map<UUID, UserIdentityLookup.UserSummary> users, UUID id) {
        UserIdentityLookup.UserSummary summary = users.get(id);
        return summary != null ? summary.nickname() : "Unknown";
    }

    public record ReportView(
            UUID id,
            UUID reporterUserId,
            String reporterNickname,
            UUID targetUserId,
            String targetNickname,
            ReportCategory category,
            ReportSourceType sourceType,
            UUID referenceId,
            String description,
            ReportStatus status,
            UUID reviewedByUserId,
            String reviewedByNickname,
            String resolutionNote,
            UUID resultingSanctionId,
            Instant createdAt,
            Instant resolvedAt
    ) {
    }

    public record SanctionView(
            UUID id,
            UUID targetUserId,
            String targetNickname,
            UUID issuedByUserId,
            String issuedByNickname,
            SanctionType type,
            SanctionStatus status,
            String reason,
            String internalNote,
            UUID reportId,
            UUID appealThreadId,
            Instant expiresAt,
            UUID revokedByUserId,
            String revokedByNickname,
            Instant revokedAt,
            String revokeReason,
            Instant createdAt
    ) {
    }

    public record PlayerSanctionView(
            UUID id,
            SanctionType type,
            SanctionStatus status,
            String reason,
            UUID appealThreadId,
            Instant expiresAt,
            Instant revokedAt,
            String revokeReason,
            Instant createdAt
    ) {
    }
}