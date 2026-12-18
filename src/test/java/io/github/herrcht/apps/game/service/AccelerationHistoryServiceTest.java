package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.GameAccelerationHistory;
import io.github.herrcht.apps.game.repository.GameAccelerationHistoryRepository;
import io.github.herrcht.apps.shared.config.GameProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccelerationHistoryServiceTest {

    @Mock
    private GameAccelerationHistoryRepository historyRepository;

    private GameProperties gameProperties;
    private AccelerationHistoryService service;

    @BeforeEach
    void setUp() {
        gameProperties = new GameProperties();
        service = new AccelerationHistoryService(gameProperties, historyRepository);
    }

    @Test
    @DisplayName("Should record initial acceleration when no previous history exists")
    void shouldRecordInitialHistory() {
        gameProperties.setAcceleration(2.0);
        when(historyRepository.findTopByOrderByRecordedAtDesc()).thenReturn(Optional.empty());

        var result = service.evaluateAndRecord(Instant.now());

        assertTrue(result.initialRecord());
        assertFalse(result.changed());
        assertEquals(2.0, result.previousAcceleration());
        assertEquals(2.0, result.currentAcceleration());
        verify(historyRepository).save(argThat(h ->
                h.getAcceleration() == 2.0 && h.getPreviousAcceleration() == null));
    }

    @Test
    @DisplayName("Should not insert duplicate record when acceleration has not changed")
    void shouldNotRecordWhenUnchanged() {
        gameProperties.setAcceleration(2.0);
        GameAccelerationHistory latest = new GameAccelerationHistory(
                UUID.randomUUID(), 2.0, null, Instant.now().minusSeconds(3600));
        when(historyRepository.findTopByOrderByRecordedAtDesc()).thenReturn(Optional.of(latest));

        var result = service.evaluateAndRecord(Instant.now());

        assertFalse(result.initialRecord());
        assertFalse(result.changed());
        assertEquals(2.0, result.previousAcceleration());
        assertEquals(2.0, result.currentAcceleration());
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should record new entry and flag change when acceleration differs from latest history")
    void shouldRecordWhenAccelerationChanged() {
        gameProperties.setAcceleration(5.0);
        GameAccelerationHistory latest = new GameAccelerationHistory(
                UUID.randomUUID(), 2.0, 1.0, Instant.now().minusSeconds(3600));
        when(historyRepository.findTopByOrderByRecordedAtDesc()).thenReturn(Optional.of(latest));

        var result = service.evaluateAndRecord(Instant.now());

        assertFalse(result.initialRecord());
        assertTrue(result.changed());
        assertEquals(2.0, result.previousAcceleration());
        assertEquals(5.0, result.currentAcceleration());
        verify(historyRepository).save(argThat(h ->
                h.getAcceleration() == 5.0 && Double.valueOf(2.0).equals(h.getPreviousAcceleration())));
    }
}