package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.Civilization;
import io.github.herrcht.apps.game.domain.EventStatus;
import io.github.herrcht.apps.game.domain.Planet;
import io.github.herrcht.apps.game.domain.ScheduledEvent;
import io.github.herrcht.apps.game.repository.CivilizationRepository;
import io.github.herrcht.apps.game.repository.PlanetRepository;
import io.github.herrcht.apps.game.repository.ScheduledEventRepository;
import io.github.herrcht.apps.shared.startup.ServerReadinessService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@EnableScheduling
public class PlanetEventWorker {

    private final ScheduledEventRepository eventRepository;
    private final PlanetRepository planetRepository;
    private final CivilizationRepository civilizationRepository;
    private final PlanetService planetService;
    private final ServerReadinessService readinessService;

    public PlanetEventWorker(ScheduledEventRepository eventRepository,
                             PlanetRepository planetRepository,
                             CivilizationRepository civilizationRepository,
                             PlanetService planetService, ServerReadinessService readinessService) {
        this.eventRepository = eventRepository;
        this.planetRepository = planetRepository;
        this.civilizationRepository = civilizationRepository;
        this.planetService = planetService;
        this.readinessService = readinessService;
    }

    @Scheduled(fixedDelayString = "${herrcht.game.event-poll-ms:5000}")
    public void processDueEvents() {
        if (!readinessService.isReady()) {
            return;
        }
        Instant now = Instant.now();
        List<ScheduledEvent> dueEvents = eventRepository
                .findAllByStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(EventStatus.PENDING, now);

        for (ScheduledEvent event : dueEvents) {
            try {
                Planet planet = planetRepository.findById(event.getTargetId()).orElse(null);
                if (planet == null) {
                    event.setStatus(EventStatus.CANCELLED);
                    eventRepository.save(event);
                    log.warn("Economy audit [SCHEDULED_EVENT_CANCELLED]: eventId={}, targetId={}, eventType={}, reason=PLANET_NOT_FOUND",
                            event.getId(), event.getTargetId(), event.getEventType());
                    continue;
                }
                Civilization civ = civilizationRepository.findById(planet.getCivilizationUserId()).orElse(null);
                if (civ == null) {
                    event.setStatus(EventStatus.CANCELLED);
                    eventRepository.save(event);
                    log.error("Economy audit [SCHEDULED_EVENT_CANCELLED]: eventId={}, planetId={}, civilizationUserId={}, eventType={}, reason=CIVILIZATION_NOT_FOUND",
                            event.getId(), planet.getId(), planet.getCivilizationUserId(), event.getEventType());
                    continue;
                }
                planetService.processSingleEvent(civ, planet, event);
            } catch (IllegalStateException ex) {
                event.setStatus(EventStatus.CANCELLED);
                eventRepository.save(event);
                log.error("Economy audit [SCHEDULED_EVENT_CANCELLED]: eventId={}, targetId={}, eventType={}, reason=INVALID_STATE_OR_PAYLOAD",
                        event.getId(), event.getTargetId(), event.getEventType(), ex);
            } catch (Exception ex) {
                log.error("Economy audit [SCHEDULED_EVENT_FAILED]: eventId={}, targetId={}, eventType={}, error={}",
                        event.getId(), event.getTargetId(), event.getEventType(), ex.getMessage(), ex);
            }
        }
    }
}