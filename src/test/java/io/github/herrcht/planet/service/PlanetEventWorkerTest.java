package io.github.herrcht.planet.service;

import io.github.herrcht.planet.domain.Civilization;
import io.github.herrcht.planet.domain.EventStatus;
import io.github.herrcht.planet.domain.EventType;
import io.github.herrcht.planet.domain.Planet;
import io.github.herrcht.planet.domain.ScheduledEvent;
import io.github.herrcht.planet.repository.CivilizationRepository;
import io.github.herrcht.planet.repository.PlanetRepository;
import io.github.herrcht.planet.repository.ScheduledEventRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlanetEventWorkerTest {

    @Mock private ScheduledEventRepository eventRepository;
    @Mock private PlanetRepository planetRepository;
    @Mock private CivilizationRepository civilizationRepository;
    @Mock private PlanetService planetService;

    private PlanetEventWorker worker;

    @BeforeEach
    void setUp() {
        worker = new PlanetEventWorker(eventRepository, planetRepository, civilizationRepository, planetService);
    }

    @Test
    @DisplayName("Should process valid due events, cancel orphaned events, skip missing civilizations and isolate errors")
    void shouldProcessAllWorkerBranches() {
        Instant now = Instant.now();

        UUID validPlanetId = UUID.randomUUID();
        UUID validUserId = UUID.randomUUID();
        Planet validPlanet = new Planet(validPlanetId, validUserId, "Terra", new BigDecimal("100"), now);
        Civilization validCiv = new Civilization(validUserId, new BigDecimal("500"), now);
        ScheduledEvent validEvent = new ScheduledEvent(UUID.randomUUID(), validPlanetId,
                EventType.RESOURCE_DEPLETED, "{}", now, now);

        UUID missingPlanetId = UUID.randomUUID();
        ScheduledEvent orphanedEvent = new ScheduledEvent(UUID.randomUUID(), missingPlanetId,
                EventType.RESOURCE_DEPLETED, "{}", now, now);

        UUID missingCivPlanetId = UUID.randomUUID();
        UUID missingCivUserId = UUID.randomUUID();
        Planet missingCivPlanet = new Planet(missingCivPlanetId, missingCivUserId, "Fantasma", new BigDecimal("100"), now);
        ScheduledEvent missingCivEvent = new ScheduledEvent(UUID.randomUUID(), missingCivPlanetId,
                EventType.RESOURCE_DEPLETED, "{}", now, now);

        UUID errorPlanetId = UUID.randomUUID();
        ScheduledEvent errorEvent = new ScheduledEvent(UUID.randomUUID(), errorPlanetId,
                EventType.BUILDING_COMPLETE, "{}", now, now);

        when(eventRepository.findAllByStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(eq(EventStatus.PENDING), any()))
                .thenReturn(List.of(orphanedEvent, missingCivEvent, errorEvent, validEvent));

        when(planetRepository.findById(missingPlanetId)).thenReturn(Optional.empty());
        when(planetRepository.findById(missingCivPlanetId)).thenReturn(Optional.of(missingCivPlanet));
        when(civilizationRepository.findById(missingCivUserId)).thenReturn(Optional.empty());

        when(planetRepository.findById(errorPlanetId)).thenThrow(new RuntimeException("DB glitch"));

        when(planetRepository.findById(validPlanetId)).thenReturn(Optional.of(validPlanet));
        when(civilizationRepository.findById(validUserId)).thenReturn(Optional.of(validCiv));

        worker.processDueEvents();

        assertEquals(EventStatus.CANCELLED, orphanedEvent.getStatus());
        verify(eventRepository).save(orphanedEvent);
        verify(planetService, times(1)).processSingleEvent(validCiv, validPlanet, validEvent);
    }
}