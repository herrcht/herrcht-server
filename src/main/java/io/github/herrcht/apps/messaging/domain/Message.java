package io.github.herrcht.apps.messaging.domain;

import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Table(name = "messages")
public class Message {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "thread_id", nullable = false, updatable = false)
    private MessageThread thread;

    @Column(name = "sender_user_id", updatable = false)
    private UUID senderUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender_type", nullable = false, length = 20, updatable = false)
    private SenderType senderType;

    @Column(name = "body", nullable = false, length = 4000, updatable = false)
    private String body;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Message() {
    }

    public Message(
            UUID id,
            MessageThread thread,
            UUID senderUserId,
            SenderType senderType,
            String body,
            Instant createdAt
    ) {
        this.id = id;
        this.thread = thread;
        this.senderUserId = senderUserId;
        this.senderType = senderType;
        this.body = body;
        this.createdAt = createdAt;
    }
}