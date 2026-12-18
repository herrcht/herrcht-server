package io.github.herrcht.apps.moderation.web.dto;

import io.github.herrcht.apps.moderation.domain.*;
import io.github.herrcht.apps.moderation.service.ModerationService;

import java.time.Instant;
import java.util.UUID;

public final class ModerationResponse {

    private ModerationResponse() {}

    public record ReportDto(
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
        public static ReportDto from(ModerationService.ReportView view) {
            return new ReportDto(
                    view.id(),
                    view.reporterUserId(),
                    view.reporterNickname(),
                    view.targetUserId(),
                    view.targetNickname(),
                    view.category(),
                    view.sourceType(),
                    view.referenceId(),
                    view.description(),
                    view.status(),
                    view.reviewedByUserId(),
                    view.reviewedByNickname(),
                    view.resolutionNote(),
                    view.resultingSanctionId(),
                    view.createdAt(),
                    view.resolvedAt()
            );
        }
    }

    public record SanctionDto(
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
        public static SanctionDto from(ModerationService.SanctionView view) {
            return new SanctionDto(
                    view.id(),
                    view.targetUserId(),
                    view.targetNickname(),
                    view.issuedByUserId(),
                    view.issuedByNickname(),
                    view.type(),
                    view.status(),
                    view.reason(),
                    view.internalNote(),
                    view.reportId(),
                    view.appealThreadId(),
                    view.expiresAt(),
                    view.revokedByUserId(),
                    view.revokedByNickname(),
                    view.revokedAt(),
                    view.revokeReason(),
                    view.createdAt()
            );
        }
    }

    public record PlayerSanctionDto(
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
        public static PlayerSanctionDto from(ModerationService.PlayerSanctionView view) {
            return new PlayerSanctionDto(
                    view.id(),
                    view.type(),
                    view.status(),
                    view.reason(),
                    view.appealThreadId(),
                    view.expiresAt(),
                    view.revokedAt(),
                    view.revokeReason(),
                    view.createdAt()
            );
        }
    }
}