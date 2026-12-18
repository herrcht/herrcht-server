package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.GameAccelerationHistory;
import io.github.herrcht.apps.game.repository.GameAccelerationHistoryRepository;
import io.github.herrcht.apps.shared.config.GameProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccelerationHistoryService {

    private final GameProperties gameProperties;
    private final GameAccelerationHistoryRepository historyRepository;

    @Transactional
    public AccelerationCheckResult evaluateAndRecord(Instant now) {
        double configured = gameProperties.getAcceleration();
        Optional<GameAccelerationHistory> latestOpt = historyRepository.findTopByOrderByRecordedAtDesc();

        if (latestOpt.isEmpty()) {
            GameAccelerationHistory initial = new GameAccelerationHistory(
                    UUID.randomUUID(), configured, null, now);
            historyRepository.save(initial);
            log.info("Economy audit [GAME_ACCELERATION_INITIALIZED]: acceleration={}x", configured);
            return new AccelerationCheckResult(configured, configured, false, true);
        }

        double previous = latestOpt.get().getAcceleration();
        boolean changed = Double.compare(previous, configured) != 0;

        if (changed) {
            GameAccelerationHistory entry = new GameAccelerationHistory(
                    UUID.randomUUID(), configured, previous, now);
            historyRepository.save(entry);
            log.info("Economy audit [GAME_ACCELERATION_CHANGED]: from={}x, to={}x", previous, configured);
        }

        return new AccelerationCheckResult(previous, configured, changed, false);
    }

    public record AccelerationCheckResult(
            double previousAcceleration,
            double currentAcceleration,
            boolean changed,
            boolean initialRecord
    ) {
    }
}