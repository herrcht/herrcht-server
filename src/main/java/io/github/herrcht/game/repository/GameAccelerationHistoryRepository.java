package io.github.herrcht.game.repository;

import io.github.herrcht.game.domain.GameAccelerationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GameAccelerationHistoryRepository extends JpaRepository<GameAccelerationHistory, UUID> {

    Optional<GameAccelerationHistory> findTopByOrderByRecordedAtDesc();
}