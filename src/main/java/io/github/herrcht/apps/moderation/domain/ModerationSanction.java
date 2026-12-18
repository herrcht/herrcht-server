package io.github.herrcht.apps.moderation.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "moderation_sanctions")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ModerationSanction {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "target_user_id", nullable = false, updatable = false)
    private UUID targetUserId;

    @Column(name = "issued_by_user_id", nullable = false, updatable = false)
    private UUID issuedByUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30, updatable = false)
    private SanctionType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SanctionStatus status;

    @Column(name = "reason", nullable = false, length = 1000, updatable = false)
    private String reason;

    @Column(name = "internal_note", length = 1000)
    private String internalNote;

    @Column(name = "report_id", updatable = false)
    private UUID reportId;

    @Column(name = "appeal_thread_id")
    private UUID appealThreadId;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_by_user_id")
    private UUID revokedByUserId;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoke_reason", length = 500)
    private String revokeReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ModerationSanction(
            UUID id,
            UUID targetUserId,
            UUID issuedByUserId,
            SanctionType type,
            String reason,
            String internalNote,
            UUID reportId,
            Instant expiresAt,
            Instant createdAt
    ) {
        this.id = id;
        this.targetUserId = targetUserId;
        this.issuedByUserId = issuedByUserId;
        this.type = type;
        this.status = SanctionStatus.ACTIVE;
        this.reason = reason;
        this.internalNote = internalNote;
        this.reportId = reportId;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public boolean isEffectiveAt(Instant now) {
        if (status != SanctionStatus.ACTIVE) {
            return false;
        }
        return expiresAt == null || expiresAt.isAfter(now);
    }
}