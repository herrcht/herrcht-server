package io.github.herrcht.planet.startup;

import io.github.herrcht.planet.domain.Civilization;
import io.github.herrcht.planet.domain.Planet;
import io.github.herrcht.planet.repository.CivilizationRepository;
import io.github.herrcht.planet.repository.PlanetRepository;
import io.github.herrcht.planet.service.AccelerationHistoryService;
import io.github.herrcht.planet.service.PlanetEconomyService;
import io.github.herrcht.planet.service.PlanetService;
import io.github.herrcht.shared.startup.ServerReadinessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class WorldStartupRunner implements ApplicationRunner {

    private final ServerReadinessService readinessService;
    private final AccelerationHistoryService accelerationHistoryService;
    private final CivilizationRepository civilizationRepository;
    private final PlanetRepository planetRepository;
    private final PlanetService planetService;
    private final PlanetEconomyService economyService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        readinessService.markStarting();
        try {
            Instant now = Instant.now();
            AccelerationHistoryService.AccelerationCheckResult check =
                    accelerationHistoryService.evaluateAndRecord(now);

            List<Planet> allPlanets = planetRepository.findAll();
            if (allPlanets.isEmpty()) {
                log.info("Startup world sync completed: no existing colonies to process.");
                return;
            }

            Map<UUID, Civilization> civilizations = civilizationRepository.findAll().stream()
                    .collect(Collectors.toMap(Civilization::getUserId, Function.identity()));

            int processedColonies = 0;
            for (Planet planet : allPlanets) {
                Civilization civ = civilizations.get(planet.getCivilizationUserId());
                if (civ == null) {
                    continue;
                }

                // 1. Processa eventos expirados pendentes e materializa até 'now' usando a aceleração anterior
                planetService.synchronizePlanetStateWithAcceleration(
                        civ, planet, now, check.previousAcceleration());

                // 2. Se houve mudança de acceleration, recalcula as taxas de produção sob a nova configuração
                if (check.changed()) {
                    economyService.recalculateRates(planet);
                    planetRepository.save(planet);
                    economyService.syncDepletionEvents(planet, now);
                }
                processedColonies++;
            }

            if (check.changed()) {
                log.info(
                        "Startup massive recalculation completed across {} colonies ({}x -> {}x).",
                        processedColonies,
                        check.previousAcceleration(),
                        check.currentAcceleration()
                );
            } else {
                log.info("Startup pending events catch-up completed across {} colonies.", processedColonies);
            }
        } finally {
            readinessService.markReady();
        }
    }
}