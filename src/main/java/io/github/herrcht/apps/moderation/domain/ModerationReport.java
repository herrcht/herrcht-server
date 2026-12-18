package io.github.herrcht.apps.moderation.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "moderation_reports")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ModerationReport {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "reporter_user_id", nullable = false, updatable = false)
    private UUID reporterUserId;

    @Column(name = "target_user_id", nullable = false, updatable = false)
    private UUID targetUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 40, updatable = false)
    private ReportCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 40, updatable = false)
    private ReportSourceType sourceType;

    @Column(name = "reference_id", updatable = false)
    private UUID referenceId;

    @Column(name = "description", nullable = false, length = 2000, updatable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ReportStatus status;

    @Column(name = "reviewed_by_user_id")
    private UUID reviewedByUserId;

    @Column(name = "resolution_note", length = 1000)
    private String resolutionNote;

    @Column(name = "resulting_sanction_id")
    private UUID resultingSanctionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public ModerationReport(
            UUID id,
            UUID reporterUserId,
            UUID targetUserId,
            ReportCategory category,
            ReportSourceType sourceType,
            UUID referenceId,
            String description,
            Instant createdAt
    ) {
        this.id = id;
        this.reporterUserId = reporterUserId;
        this.targetUserId = targetUserId;
        this.category = category;
        this.sourceType = sourceType;
        this.referenceId = referenceId;
        this.description = description;
        this.status = ReportStatus.OPEN;
        this.createdAt = createdAt;
    }

    public boolean isClosed() {
        return status == ReportStatus.RESOLVED || status == ReportStatus.DISMISSED;
    }
}