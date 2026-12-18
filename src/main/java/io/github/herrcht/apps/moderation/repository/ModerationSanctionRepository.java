package io.github.herrcht.apps.moderation.repository;

import io.github.herrcht.apps.moderation.domain.ModerationSanction;
import io.github.herrcht.apps.moderation.domain.SanctionStatus;
import io.github.herrcht.apps.moderation.domain.SanctionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ModerationSanctionRepository extends JpaRepository<ModerationSanction, UUID> {

    Page<ModerationSanction> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<ModerationSanction> findAllByStatusOrderByCreatedAtDesc(SanctionStatus status, Pageable pageable);

    Page<ModerationSanction> findAllByTargetUserIdOrderByCreatedAtDesc(UUID targetUserId, Pageable pageable);

    @Query("""
            SELECT s FROM ModerationSanction s
            WHERE s.targetUserId = :targetUserId
              AND s.status = 'ACTIVE'
              AND s.type IN :types
              AND (s.expiresAt IS NULL OR s.expiresAt > :now)
            ORDER BY s.createdAt DESC
            """)
    List<ModerationSanction> findEffectiveSanctions(
            @Param("targetUserId") UUID targetUserId,
            @Param("types") Collection<SanctionType> types,
            @Param("now") Instant now
    );

    @Modifying
    @Query("""
            UPDATE ModerationSanction s
            SET s.status = 'EXPIRED'
            WHERE s.status = 'ACTIVE'
              AND s.expiresAt IS NOT NULL
              AND s.expiresAt <= :now
            """)
    int expireElapsedSanctions(@Param("now") Instant now);
}