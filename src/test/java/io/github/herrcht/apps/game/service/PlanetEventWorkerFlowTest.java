package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.*;
import io.github.herrcht.apps.game.repository.*;
import io.github.herrcht.apps.shared.config.GameProperties;
import io.github.herrcht.apps.shared.startup.ServerReadinessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlanetEventWorkerFlowTest {

    @Mock private ScheduledEventRepository eventRepository;
    @Mock private PlanetRepository planetRepository;
    @Mock private CivilizationRepository civilizationRepository;
    @Mock private PlanetResourceRepository resourceRepository;
    @Mock private PlanetBuildingRepository buildingRepository;
    @Mock private PlanetEconomyService economyService;
    @Mock private ColonyNameGeneratorService nameGeneratorService;
    @Mock private ServerReadinessService readinessService;

    private PlanetService planetService;
    private PlanetEventWorker worker;

    @BeforeEach
    void setUp() {
        GameProperties gameProperties = new GameProperties();
        gameProperties.setAcceleration(1.0);
        BuildingCatalog catalog = new BuildingCatalog();

        planetService = new PlanetService(
                gameProperties,
                catalog,
                civilizationRepository,
                planetRepository,
                resourceRepository,
                buildingRepository,
                eventRepository,
                economyService,
                nameGeneratorService
        );
        worker = new PlanetEventWorker(
                eventRepository, planetRepository, civilizationRepository, planetService, readinessService
        );
    }

    @Test
    @DisplayName("Worker não deve executar o ciclo de eventos enquanto o servidor estiver em STARTING")
    void shouldGuardWorkerUntilServerIsReady() {
        when(readinessService.isReady()).thenReturn(false);

        worker.processDueEvents();

        verifyNoInteractions(eventRepository, planetRepository, civilizationRepository, economyService);
    }

    @Test
    @DisplayName("Deve ignorar evento já cancelado no banco mesmo se veio PENDING na lista em memória do Worker")
    void shouldSkipStaleEventCancelledByPreviousEventInSameBatch() {
        when(readinessService.isReady()).thenReturn(true);

        Instant now = Instant.now();
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Planet planet = new Planet(planetId, userId, "Nova Aurora", new BigDecimal("100"), now.minusSeconds(60));
        Civilization civ = new Civilization(userId, new BigDecimal("500"), now.minusSeconds(60));

        ScheduledEvent staleEvent = new ScheduledEvent(
                UUID.randomUUID(), planetId, EventType.RESOURCE_DEPLETED, "{\"resourceType\":\"WATER\"}", now, now
        );
        // Estado real no banco já foi alterado para CANCELLED pelo evento anterior do mesmo lote
        ScheduledEvent freshCancelled = new ScheduledEvent(
                staleEvent.getId(), planetId, EventType.RESOURCE_DEPLETED, "{\"resourceType\":\"WATER\"}", now, now
        );
        freshCancelled.setStatus(EventStatus.CANCELLED);

        when(eventRepository.findAllByStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(eq(EventStatus.PENDING), any()))
                .thenReturn(List.of(staleEvent));
        when(planetRepository.findById(planetId)).thenReturn(Optional.of(planet));
        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(eventRepository.findById(staleEvent.getId())).thenReturn(Optional.of(freshCancelled));

        worker.processDueEvents();

        verify(economyService, never()).materializeUntil(any(), any(), any(), anyDouble());
        verify(economyService, never()).recalculateRates(any());
        verify(eventRepository, never()).save(any());
    }

    @Test
    @DisplayName("Ciclo completo do Worker: BUILDING_COMPLETE evolui prédio, recalcula taxas e marca PROCESSED")
    void shouldCompleteFullBuildingEventCycleThroughWorker() {
        when(readinessService.isReady()).thenReturn(true);

        Instant now = Instant.now();
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Planet planet = new Planet(planetId, userId, "Nova Aurora", new BigDecimal("100"), now.minusSeconds(60));
        Civilization civ = new Civilization(userId, new BigDecimal("500"), now.minusSeconds(60));
        PlanetBuilding powerPlant = new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.POWER_PLANT, 1);

        ScheduledEvent buildEvent = new ScheduledEvent(
                UUID.randomUUID(),
                planetId,
                EventType.BUILDING_COMPLETE,
                "{\"buildingType\":\"POWER_PLANT\",\"targetLevel\":2}",
                now,
                now.minusSeconds(60)
        );

        when(eventRepository.findAllByStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(eq(EventStatus.PENDING), any()))
                .thenReturn(List.of(buildEvent));
        when(planetRepository.findById(planetId)).thenReturn(Optional.of(planet));
        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(eventRepository.findById(buildEvent.getId())).thenReturn(Optional.of(buildEvent));
        when(buildingRepository.findByPlanetIdAndBuildingType(planetId, BuildingType.POWER_PLANT))
                .thenReturn(Optional.of(powerPlant));

        worker.processDueEvents();

        assertEquals(2, powerPlant.getLevel());
        assertEquals(EventStatus.PROCESSED, buildEvent.getStatus());
        verify(economyService).materializeUntil(civ, planet, now, 1.0);
        verify(economyService).recalculateRates(planet);
        verify(economyService).syncDepletionEvents(planet, now, 1.0);
        verify(eventRepository).save(buildEvent);
    }
}