package io.github.herrcht.planet.repository;

import io.github.herrcht.planet.domain.EventStatus;
import io.github.herrcht.planet.domain.EventType;
import io.github.herrcht.planet.domain.ScheduledEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduledEventRepository extends JpaRepository<ScheduledEvent, UUID> {
    List<ScheduledEvent> findAllByTargetIdAndStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(
            UUID targetId, EventStatus status, Instant now);

    List<ScheduledEvent> findAllByTargetIdAndStatusOrderByExecuteAtAsc(
            UUID targetId, EventStatus status);

    boolean existsByTargetIdAndEventTypeAndStatus(
            UUID targetId, EventType eventType, EventStatus status);

    List<ScheduledEvent> findAllByStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(
            EventStatus status, Instant now);
}