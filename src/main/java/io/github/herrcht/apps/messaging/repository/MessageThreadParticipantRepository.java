package io.github.herrcht.apps.messaging.repository;

import io.github.herrcht.apps.messaging.domain.ChannelType;
import io.github.herrcht.apps.messaging.domain.MessageThreadParticipant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageThreadParticipantRepository extends JpaRepository<MessageThreadParticipant, UUID> {

    Optional<MessageThreadParticipant> findByThreadIdAndUserId(UUID threadId, UUID userId);

    List<MessageThreadParticipant> findAllByThreadId(UUID threadId);

    @Query("""
            SELECT p FROM MessageThreadParticipant p
            JOIN FETCH p.thread t
            WHERE p.userId = :userId
              AND p.deletedAt IS NULL
              AND p.archived = :archived
              AND (:channelType IS NULL OR t.channelType = :channelType)
            ORDER BY t.lastMessageAt DESC
            """)
    Page<MessageThreadParticipant> findInboxByUser(
            @Param("userId") UUID userId,
            @Param("archived") boolean archived,
            @Param("channelType") ChannelType channelType,
            Pageable pageable
    );

    @Query("""
            SELECT COUNT(p) FROM MessageThreadParticipant p
            JOIN p.thread t
            WHERE p.userId = :userId
              AND p.deletedAt IS NULL
              AND p.archived = false
              AND (p.lastReadAt IS NULL OR t.lastMessageAt > p.lastReadAt)
            """)
    long countUnreadByUserId(@Param("userId") UUID userId);
}