package io.github.herrcht.planet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Table(name = "scheduled_events")
public class ScheduledEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 50)
    private EventType eventType;

    @Column(name = "payload", nullable = false, length = 4000)
    private String payload;

    @Setter
    @Column(name = "execute_at", nullable = false)
    private Instant executeAt;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EventStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ScheduledEvent() {
    }

    public ScheduledEvent(UUID id, UUID targetId, EventType eventType,
                          String payload, Instant executeAt, Instant createdAt) {
        this.id = id;
        this.targetId = targetId;
        this.eventType = eventType;
        this.payload = payload;
        this.executeAt = executeAt;
        this.status = EventStatus.PENDING;
        this.createdAt = createdAt;
    }

}