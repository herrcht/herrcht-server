package io.github.herrcht.apps.messaging.repository;

import io.github.herrcht.apps.messaging.domain.ChannelType;
import io.github.herrcht.apps.messaging.domain.MessageThread;
import io.github.herrcht.apps.messaging.domain.ThreadStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MessageThreadRepository extends JpaRepository<MessageThread, UUID> {

    Page<MessageThread> findAllByChannelTypeAndStatusOrderByLastMessageAtDesc(
            ChannelType channelType,
            ThreadStatus status,
            Pageable pageable
    );

    Page<MessageThread> findAllByChannelTypeOrderByLastMessageAtDesc(
            ChannelType channelType,
            Pageable pageable
    );

    Optional<MessageThread> findByChannelTypeAndReferenceTypeAndReferenceId(
            ChannelType channelType,
            String referenceType,
            UUID referenceId
    );
}