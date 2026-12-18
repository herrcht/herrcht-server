package io.github.herrcht.apps.game.startup;

import io.github.herrcht.apps.game.domain.Civilization;
import io.github.herrcht.apps.game.domain.Planet;
import io.github.herrcht.apps.game.repository.CivilizationRepository;
import io.github.herrcht.apps.game.repository.PlanetRepository;
import io.github.herrcht.apps.game.service.AccelerationHistoryService;
import io.github.herrcht.apps.game.service.PlanetEconomyService;
import io.github.herrcht.apps.game.service.PlanetService;
import io.github.herrcht.apps.shared.startup.ServerReadinessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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
            int processedColonies = 0;

            if (!allPlanets.isEmpty()) {
                Map<UUID, Civilization> civilizations = civilizationRepository.findAll().stream()
                        .collect(Collectors.toMap(Civilization::getUserId, Function.identity()));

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
            }

            registerReadinessAfterCommit();

            if (allPlanets.isEmpty()) {
                log.info("Startup world sync completed: no existing colonies to process (acceleration={}x).",
                        check.currentAcceleration());
            } else if (check.changed()) {
                log.info(
                        "Economy audit [STARTUP_MASSIVE_RECALCULATION]: processedColonies={}, fromAcceleration={}x, toAcceleration={}x",
                        processedColonies,
                        check.previousAcceleration(),
                        check.currentAcceleration()
                );
            } else {
                log.info("Startup pending events catch-up completed across {} colonies (acceleration={}x).",
                        processedColonies, check.currentAcceleration());
            }
        } catch (RuntimeException ex) {
            log.error("Critical error during startup world synchronization; keeping server in STARTING (unavailable) state.", ex);
            throw ex;
        }
    }

    private void registerReadinessAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    readinessService.markReady();
                    log.info("Startup transaction committed. Server is now READY.");
                }
            });
        } else {
            readinessService.markReady();
        }
    }
}