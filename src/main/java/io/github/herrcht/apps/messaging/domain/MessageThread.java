package io.github.herrcht.apps.messaging.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Table(name = "message_threads")
public class MessageThread {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel_type", nullable = false, length = 30, updatable = false)
    private ChannelType channelType;

    @Setter
    @Column(name = "subject", nullable = false, length = 140)
    private String subject;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ThreadStatus status;

    @Column(name = "reference_type", length = 40, updatable = false)
    private String referenceType;

    @Column(name = "reference_id", updatable = false)
    private UUID referenceId;

    @Column(name = "created_by_user_id", updatable = false)
    private UUID createdByUserId;

    @Setter
    @Column(name = "last_message_at", nullable = false)
    private Instant lastMessageAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MessageThread() {
    }

    public MessageThread(
            UUID id,
            ChannelType channelType,
            String subject,
            ThreadStatus status,
            String referenceType,
            UUID referenceId,
            UUID createdByUserId,
            Instant now
    ) {
        this.id = id;
        this.channelType = channelType;
        this.subject = subject;
        this.status = status;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.createdByUserId = createdByUserId;
        this.lastMessageAt = now;
        this.createdAt = now;
    }
}