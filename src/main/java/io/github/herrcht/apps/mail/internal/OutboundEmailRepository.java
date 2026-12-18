package io.github.herrcht.apps.mail.internal;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboundEmailRepository extends JpaRepository<OutboundEmailEntity, UUID> {

    Optional<OutboundEmailEntity> findByIdempotencyKey(String idempotencyKey);

    List<OutboundEmailEntity> findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            OutboundEmailStatus status,
            OffsetDateTime now,
            Pageable pageable
    );

    List<OutboundEmailEntity> findByStatusAndProcessingStartedAtBefore(
            OutboundEmailStatus status,
            OffsetDateTime threshold
    );
}