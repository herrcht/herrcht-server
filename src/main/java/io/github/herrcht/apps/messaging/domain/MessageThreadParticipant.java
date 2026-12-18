package io.github.herrcht.apps.messaging.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Table(
        name = "message_thread_participants",
        uniqueConstraints = @UniqueConstraint(name = "uk_thread_participant", columnNames = {"thread_id", "user_id"})
)
public class MessageThreadParticipant {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "thread_id", nullable = false, updatable = false)
    private MessageThread thread;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private ParticipantRole role;

    @Setter
    @Column(name = "last_read_at")
    private Instant lastReadAt;

    @Setter
    @Column(name = "archived", nullable = false)
    private boolean archived;

    @Setter
    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    protected MessageThreadParticipant() {
    }

    public MessageThreadParticipant(
            UUID id,
            MessageThread thread,
            UUID userId,
            ParticipantRole role,
            Instant lastReadAt,
            Instant joinedAt
    ) {
        this.id = id;
        this.thread = thread;
        this.userId = userId;
        this.role = role;
        this.lastReadAt = lastReadAt;
        this.archived = false;
        this.deletedAt = null;
        this.joinedAt = joinedAt;
    }

    public boolean isUnread() {
        return lastReadAt == null || thread.getLastMessageAt().isAfter(lastReadAt);
    }
}