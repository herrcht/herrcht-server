package io.github.herrcht.apps.game.startup;

import io.github.herrcht.apps.game.domain.Civilization;
import io.github.herrcht.apps.game.domain.Planet;
import io.github.herrcht.apps.game.repository.CivilizationRepository;
import io.github.herrcht.apps.game.repository.PlanetRepository;
import io.github.herrcht.apps.game.service.AccelerationHistoryService;
import io.github.herrcht.apps.game.service.PlanetEconomyService;
import io.github.herrcht.apps.game.service.PlanetService;
import io.github.herrcht.apps.shared.startup.ServerReadinessService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorldStartupRunnerTest {

    @Mock private AccelerationHistoryService historyService;
    @Mock private CivilizationRepository civilizationRepository;
    @Mock private PlanetRepository planetRepository;
    @Mock private PlanetService planetService;
    @Mock private PlanetEconomyService economyService;

    @AfterEach
    void cleanUpSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("Should mark server READY only after transaction commit")
    void shouldMarkReadyOnlyAfterCommit() {
        ServerReadinessService readiness = new ServerReadinessService();
        WorldStartupRunner runner = new WorldStartupRunner(
                readiness, historyService, civilizationRepository, planetRepository, planetService, economyService);

        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        Planet planet = new Planet(UUID.randomUUID(), userId, "Nova Prime", new BigDecimal("100"), now);

        when(historyService.evaluateAndRecord(any()))
                .thenReturn(new AccelerationHistoryService.AccelerationCheckResult(1.0, 4.0, true, false));
        when(planetRepository.findAll()).thenReturn(List.of(planet));
        when(civilizationRepository.findAll()).thenReturn(List.of(civ));

        TransactionSynchronizationManager.initSynchronization();
        runner.run(new DefaultApplicationArguments());

        // Before commit: still STARTING (not ready yet)
        assertFalse(readiness.isReady(), "Server must NOT be ready before transaction commit");
        verify(planetService).synchronizePlanetStateWithAcceleration(eq(civ), eq(planet), any(), eq(1.0));
        verify(economyService).recalculateRates(planet);
        verify(planetRepository).save(planet);
        verify(economyService).syncDepletionEvents(eq(planet), any());

        // Simulate Spring transaction commit
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        assertTrue(readiness.isReady(), "Server must become READY after transaction commit");
    }

    @Test
    @DisplayName("Should remain in STARTING state when synchronization throws exception")
    void shouldRemainStartingOnSynchronizationFailure() {
        ServerReadinessService readiness = new ServerReadinessService();
        WorldStartupRunner runner = new WorldStartupRunner(
                readiness, historyService, civilizationRepository, planetRepository, planetService, economyService);

        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        Planet planet = new Planet(UUID.randomUUID(), userId, "Nova Prime", new BigDecimal("100"), now);

        when(historyService.evaluateAndRecord(any()))
                .thenReturn(new AccelerationHistoryService.AccelerationCheckResult(1.0, 2.0, true, false));
        when(planetRepository.findAll()).thenReturn(List.of(planet));
        when(civilizationRepository.findAll()).thenReturn(List.of(civ));
        doThrow(new IllegalStateException("Corrupted event payload"))
                .when(planetService).synchronizePlanetStateWithAcceleration(any(), any(), any(), anyDouble());

        TransactionSynchronizationManager.initSynchronization();
        assertThrows(IllegalStateException.class, () -> runner.run(new DefaultApplicationArguments()));

        assertFalse(readiness.isReady());
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    @Test
    @DisplayName("Should remain in STARTING state when persistence fails")
    void shouldRemainStartingOnPersistenceFailure() {
        ServerReadinessService readiness = new ServerReadinessService();
        WorldStartupRunner runner = new WorldStartupRunner(
                readiness, historyService, civilizationRepository, planetRepository, planetService, economyService);

        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        Planet planet = new Planet(UUID.randomUUID(), userId, "Nova Prime", new BigDecimal("100"), now);

        when(historyService.evaluateAndRecord(any()))
                .thenReturn(new AccelerationHistoryService.AccelerationCheckResult(1.0, 3.0, true, false));
        when(planetRepository.findAll()).thenReturn(List.of(planet));
        when(civilizationRepository.findAll()).thenReturn(List.of(civ));
        when(planetRepository.save(planet)).thenThrow(new DataIntegrityViolationException("DB constraint failure"));

        assertThrows(DataIntegrityViolationException.class, () -> runner.run(new DefaultApplicationArguments()));
        assertFalse(readiness.isReady());
    }
}