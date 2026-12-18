package io.github.herrcht.apps.messaging.repository;

import io.github.herrcht.apps.messaging.domain.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    Page<Message> findAllByThreadIdOrderByCreatedAtAsc(UUID threadId, Pageable pageable);

    Optional<Message> findTopByThreadIdOrderByCreatedAtDesc(UUID threadId);
}