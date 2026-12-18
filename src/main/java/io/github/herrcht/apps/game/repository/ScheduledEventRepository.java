package io.github.herrcht.apps.game.repository;

import io.github.herrcht.apps.game.domain.EventStatus;
import io.github.herrcht.apps.game.domain.EventType;
import io.github.herrcht.apps.game.domain.ScheduledEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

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