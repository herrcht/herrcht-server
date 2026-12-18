package io.github.herrcht.apps.moderation.repository;

import io.github.herrcht.apps.moderation.domain.ModerationReport;
import io.github.herrcht.apps.moderation.domain.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface ModerationReportRepository extends JpaRepository<ModerationReport, UUID> {

    Page<ModerationReport> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<ModerationReport> findAllByStatusOrderByCreatedAtDesc(ReportStatus status, Pageable pageable);

    Page<ModerationReport> findAllByTargetUserIdOrderByCreatedAtDesc(UUID targetUserId, Pageable pageable);

    long countByReporterUserIdAndCreatedAtAfter(UUID reporterUserId, Instant since);

    boolean existsByReporterUserIdAndTargetUserIdAndStatusIn(
            UUID reporterUserId,
            UUID targetUserId,
            Iterable<ReportStatus> statuses
    );
}