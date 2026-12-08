package io.github.herrcht.planet.service;

import io.github.herrcht.planet.domain.Civilization;
import io.github.herrcht.planet.domain.EventStatus;
import io.github.herrcht.planet.domain.Planet;
import io.github.herrcht.planet.domain.ScheduledEvent;
import io.github.herrcht.planet.repository.CivilizationRepository;
import io.github.herrcht.planet.repository.PlanetRepository;
import io.github.herrcht.planet.repository.ScheduledEventRepository;
import java.time.Instant;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@EnableScheduling
public class PlanetEventWorker {

    private final ScheduledEventRepository eventRepository;
    private final PlanetRepository planetRepository;
    private final CivilizationRepository civilizationRepository;
    private final PlanetService planetService;

    public PlanetEventWorker(ScheduledEventRepository eventRepository,
                             PlanetRepository planetRepository,
                             CivilizationRepository civilizationRepository,
                             PlanetService planetService) {
        this.eventRepository = eventRepository;
        this.planetRepository = planetRepository;
        this.civilizationRepository = civilizationRepository;
        this.planetService = planetService;
    }

    @Scheduled(fixedDelayString = "${herrcht.game.event-poll-ms:5000}")
    public void processDueEvents() {
        Instant now = Instant.now();
        List<ScheduledEvent> dueEvents = eventRepository
                .findAllByStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(EventStatus.PENDING, now);

        for (ScheduledEvent event : dueEvents) {
            try {
                Planet planet = planetRepository.findById(event.getTargetId()).orElse(null);
                if (planet == null) {
                    event.setStatus(EventStatus.CANCELLED);
                    eventRepository.save(event);
                    continue;
                }
                Civilization civ = civilizationRepository.findById(planet.getCivilizationUserId()).orElse(null);
                if (civ == null) {
                    continue;
                }
                planetService.processSingleEvent(civ, planet, event);
            } catch (Exception ex) {
                log.error("Failed to process scheduled event {}: {}", event.getId(), ex.getMessage(), ex);
            }
        }
    }
}