package io.github.herrcht.game.service;

import io.github.herrcht.game.domain.*;
import io.github.herrcht.game.exception.PlanetDomainException;
import io.github.herrcht.game.repository.*;
import io.github.herrcht.shared.config.GameProperties;
import io.github.herrcht.shared.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class PlanetService {

    private static final Pattern BUILDING_TYPE_PATTERN = Pattern.compile("\"buildingType\"\\s*:\\s*\"([A-Z_]+)\"");

    private final GameProperties gameProperties;
    private final BuildingCatalog catalog;
    private final CivilizationRepository civilizationRepository;
    private final PlanetRepository planetRepository;
    private final PlanetResourceRepository resourceRepository;
    private final PlanetBuildingRepository buildingRepository;
    private final ScheduledEventRepository eventRepository;
    private final PlanetEconomyService economyService;
    private final ColonyNameGeneratorService nameGeneratorService;

    public PlanetService(GameProperties gameProperties,
                         BuildingCatalog catalog,
                         CivilizationRepository civilizationRepository,
                         PlanetRepository planetRepository,
                         PlanetResourceRepository resourceRepository,
                         PlanetBuildingRepository buildingRepository,
                         ScheduledEventRepository eventRepository,
                         PlanetEconomyService economyService,
                         ColonyNameGeneratorService nameGeneratorService) {
        this.gameProperties = gameProperties;
        this.catalog = catalog;
        this.civilizationRepository = civilizationRepository;
        this.planetRepository = planetRepository;
        this.resourceRepository = resourceRepository;
        this.buildingRepository = buildingRepository;
        this.eventRepository = eventRepository;
        this.economyService = economyService;
        this.nameGeneratorService = nameGeneratorService;
    }

    /**
     * Renomeia uma colónia pertencente ao jogador e retorna o estado atualizado do planeta.
     */
    @Transactional
    public PlanetSnapshot renamePlanet(UUID userId, UUID planetId, String newName) {
        Instant now = Instant.now();
        Civilization civ = civilizationRepository.findById(userId)
                .orElseThrow(() -> new PlanetDomainException(ErrorCode.CIVILIZATION_NOT_FOUND));
        Planet planet = planetRepository.findByIdAndCivilizationUserId(planetId, userId)
                .orElseThrow(() -> {
                    log.warn("Economy audit [PLANET_RENAME_REJECTED]: userId={}, planetId={}, reason={}",
                            userId, planetId, ErrorCode.PLANET_NOT_FOUND.name());
                    return new PlanetDomainException(ErrorCode.PLANET_NOT_FOUND);
                });

        String previousName = sanitizeForLog(planet.getName());
        String trimmedName = newName.trim();
        planet.setName(trimmedName);
        planetRepository.save(planet);

        synchronizePlanetState(civ, planet, now);
        log.info("Economy audit [PLANET_RENAMED]: userId={}, planetId={}, from=\"{}\", to=\"{}\"",
                userId, planetId, previousName, sanitizeForLog(trimmedName));
        return buildSnapshot(civ, planet, now);
    }

    /**
     * Garante que o jogador tenha uma civilização e planeta capital (auto-fundação)
     * e retorna o estado totalmente atualizado até o instante atual.
     */
    @Transactional
    public PlanetSnapshot getOrInitializeCapital(UUID userId) {
        Instant now = Instant.now();
        Civilization civ = civilizationRepository.findById(userId)
                .orElseGet(() -> initializeCapitalColony(userId, now));

        List<Planet> planets = planetRepository.findAllByCivilizationUserId(userId);
        Planet target;
        if (planets.isEmpty()) {
            civ = initializeCapitalColony(userId, now);
            target = planetRepository.findAllByCivilizationUserId(userId).getFirst();
        } else {
            UUID capitalId = civ.getCapitalPlanetId();
            target = planets.stream()
                    .filter(p -> p.getId().equals(capitalId))
                    .findFirst()
                    .orElseGet(planets::getFirst);
        }

        synchronizePlanetState(civ, target, now);
        return buildSnapshot(civ, target, now);
    }

    /**
     * Inicia a melhoria de uma construção no planeta do jogador (1 fila ativa por planeta).
     */
    @Transactional
    public PlanetSnapshot startBuildingUpgrade(UUID userId, UUID planetId, BuildingType buildingType) {
        Instant now = Instant.now();
        Civilization civ = civilizationRepository.findById(userId)
                .orElseThrow(() -> new PlanetDomainException(ErrorCode.CIVILIZATION_NOT_FOUND));
        Planet planet = planetRepository.findByIdAndCivilizationUserId(planetId, userId)
                .orElseThrow(() -> {
                    log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, reason={}",
                            userId, planetId, buildingType, ErrorCode.PLANET_NOT_FOUND.name());
                    return new PlanetDomainException(ErrorCode.PLANET_NOT_FOUND);
                });

        // 1. Catch-up cronológico e materialização até agora
        synchronizePlanetState(civ, planet, now);

        // 2. Verifica se já existe obra em andamento neste planeta
        if (eventRepository.existsByTargetIdAndEventTypeAndStatus(
                planet.getId(), EventType.BUILDING_COMPLETE, EventStatus.PENDING)) {
            log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, reason={}",
                    userId, planetId, buildingType, ErrorCode.BUILDING_UPGRADE_IN_PROGRESS.name());
            throw new PlanetDomainException(ErrorCode.BUILDING_UPGRADE_IN_PROGRESS);
        }

        Map<BuildingType, Integer> levels = economyService.loadBuildingLevels(planet.getId());
        int currentLevel = levels.getOrDefault(buildingType, 0);
        int adminLevel = levels.getOrDefault(BuildingType.ADMINISTRATIVE_CENTER, 1);

        BuildingCatalog.BuildingSpec spec = catalog.get(buildingType);
        Map<ResourceType, BigDecimal> resourceCosts = spec.upgradeResourceCosts(currentLevel, planet.getCorruption());
        BigDecimal creditCost = spec.upgradeCreditCost(currentLevel, planet.getCorruption());

        // 3. Valida créditos globais e recursos planetários
        if (civ.getCredits().compareTo(creditCost) < 0) {
            log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, level={}, reason={}, requiredCredits={}, availableCredits={}",
                    userId, planetId, buildingType, currentLevel + 1, ErrorCode.INSUFFICIENT_CREDITS.name(), creditCost, civ.getCredits());
            throw new PlanetDomainException(ErrorCode.INSUFFICIENT_CREDITS);
        }

        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());
        for (PlanetResource res : resources) {
            BigDecimal required = resourceCosts.getOrDefault(res.getResourceType(), BigDecimal.ZERO);
            if (res.getAmount().compareTo(required) < 0) {
                log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, level={}, reason={}, resource={}, required={}, available={}",
                        userId, planetId, buildingType, currentLevel + 1, ErrorCode.INSUFFICIENT_RESOURCE.name(),
                        res.getResourceType(), required, res.getAmount());
                throw new PlanetDomainException(ErrorCode.INSUFFICIENT_RESOURCE);
            }
        }

        // 4. Debita custos
        civ.setCredits(civ.getCredits().subtract(creditCost));
        civ.setUpdatedAt(now);
        civilizationRepository.save(civ);

        for (PlanetResource res : resources) {
            BigDecimal required = resourceCosts.getOrDefault(res.getResourceType(), BigDecimal.ZERO);
            if (required.compareTo(BigDecimal.ZERO) > 0) {
                res.setAmount(res.getAmount().subtract(required));
            }
        }
        resourceRepository.saveAll(resources);

        // 5. Agenda evento exato de conclusão da obra
        long durationSeconds = spec.upgradeDurationSeconds(
                currentLevel, adminLevel, planet.getCorruption(), gameProperties.getAcceleration());
        Instant finishesAt = now.plusSeconds(durationSeconds);

        UUID eventId = UUID.randomUUID();
        String payload = "{\"buildingType\":\"" + buildingType.name() + "\",\"targetLevel\":" + (currentLevel + 1) + "}";
        eventRepository.save(new ScheduledEvent(
                eventId,
                planet.getId(),
                EventType.BUILDING_COMPLETE,
                payload,
                finishesAt,
                now
        ));

        log.info("Economy audit [BUILDING_UPGRADE_STARTED]: eventId={}, userId={}, planetId={}, building={}, fromLevel={}, toLevel={}, durationSeconds={}, acceleration={}x, creditCost={}, resourceCosts={}, remainingCredits={}, finishesAt={}",
                eventId, userId, planetId, buildingType, currentLevel, currentLevel + 1,
                durationSeconds, gameProperties.getAcceleration(), creditCost, resourceCosts, civ.getCredits(), finishesAt);

        economyService.syncDepletionEvents(planet, now);
        return buildSnapshot(civ, planet, now);
    }

    /**
     * Processa em ordem cronológica todos os eventos vencidos até 'now' e materializa o estado final
     * usando a aceleração atual configurada no servidor.
     */
    @Transactional
    public void synchronizePlanetState(Civilization civ, Planet planet, Instant now) {
        synchronizePlanetStateWithAcceleration(civ, planet, now, gameProperties.getAcceleration());
    }

    @Transactional
    public void processSingleEvent(Civilization civ, Planet planet, ScheduledEvent event) {
        processSingleEventWithAcceleration(civ, planet, event, gameProperties.getAcceleration());
    }

    /**
     * Sincroniza o planeta até 'now' usando um fator de aceleração específico
     * (utilizado no startup para processar o período anterior a uma mudança de aceleração).
     */
    @Transactional
    public void synchronizePlanetStateWithAcceleration(
            Civilization civ,
            Planet planet,
            Instant now,
            double effectiveAcceleration
    ) {
        List<ScheduledEvent> dueEvents = eventRepository
                .findAllByTargetIdAndStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(
                        planet.getId(), EventStatus.PENDING, now);

        for (ScheduledEvent event : dueEvents) {
            processSingleEventWithAcceleration(civ, planet, event, effectiveAcceleration);
        }

        economyService.materializeUntil(civ, planet, now, effectiveAcceleration);
        civilizationRepository.save(civ);
        planetRepository.save(planet);
        economyService.syncDepletionEvents(planet, now);
    }

    @Transactional
    public void processSingleEventWithAcceleration(
            Civilization civ,
            Planet planet,
            ScheduledEvent event,
            double effectiveAcceleration
    ) {
        if (event.getStatus() != EventStatus.PENDING) {
            return;
        }
        Instant eventTime = event.getExecuteAt();
        economyService.materializeUntil(civ, planet, eventTime, effectiveAcceleration);

        if (event.getEventType() == EventType.BUILDING_COMPLETE) {
            BuildingType type = extractBuildingType(event.getPayload());
            PlanetBuilding building = buildingRepository.findByPlanetIdAndBuildingType(planet.getId(), type)
                    .orElseGet(() -> new PlanetBuilding(UUID.randomUUID(), planet.getId(), type, 0));
            building.setLevel(building.getLevel() + 1);
            buildingRepository.save(building);
            long lagMs = Math.max(0L, Duration.between(eventTime, Instant.now()).toMillis());
            log.info("Economy audit [BUILDING_COMPLETED]: eventId={}, userId={}, planetId={}, building={}, newLevel={}, scheduledFor={}, lagMs={}",
                    event.getId(), civ.getUserId(), planet.getId(), type, building.getLevel(), eventTime, lagMs);
        } else if (event.getEventType() == EventType.RESOURCE_DEPLETED) {
            log.info("Economy audit [DEPLETION_EVENT_PROCESSED]: eventId={}, userId={}, planetId={}, payload={}, scheduledFor={}",
                    event.getId(), civ.getUserId(), planet.getId(), event.getPayload(), eventTime);
        }

        // Recalcula taxas com o novo estado (pós-construção ou pós-escassez)
        economyService.recalculateRates(planet);
        event.setStatus(EventStatus.PROCESSED);
        eventRepository.save(event);

        civilizationRepository.save(civ);
        planetRepository.save(planet);
        economyService.syncDepletionEvents(planet, eventTime);
    }

    /**
     * Funda a civilização inicial do jogador junto com sua colônia capital,
     * utilizando um nome inicial gerado pelo ColonyNameGeneratorService e
     * aplicando o pacote starter configurado.
     */
    private Civilization initializeCapitalColony(UUID userId, Instant now) {
        GameProperties.StarterConfig starter = gameProperties.getStarter();

        Civilization civ = civilizationRepository.findById(userId)
                .orElseGet(() -> civilizationRepository.save(new Civilization(userId, starter.getCredits(), now)));

        UUID planetId = UUID.randomUUID();
        String capitalName = nameGeneratorService.generateName();
        Planet capital = new Planet(planetId, userId, capitalName, starter.getPopulation(), now);
        planetRepository.save(capital);

        civ.setCapitalPlanetId(planetId);
        civ.setUpdatedAt(now);
        civilizationRepository.save(civ);

        Set<BuildingType> starterSet = EnumSet.noneOf(BuildingType.class);
        for (String name : starter.getBuildings()) {
            try {
                starterSet.add(BuildingType.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                log.warn("Configuration warning [INVALID_STARTER_BUILDING]: buildingName={}", name);
            }
        }
        starterSet.add(BuildingType.ADMINISTRATIVE_CENTER);

        for (BuildingType type : BuildingType.values()) {
            int initialLevel = starterSet.contains(type) ? 1 : 0;
            buildingRepository.save(new PlanetBuilding(UUID.randomUUID(), planetId, type, initialLevel));
        }

        resourceRepository.saveAll(List.of(
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                        starter.getFood(), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000")),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                        starter.getWater(), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000")),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.CONSTRUCTION_MATERIALS,
                        starter.getConstructionMaterials(), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000")),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MINERALS,
                        starter.getMinerals(), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000"))
        ));

        economyService.recalculateRates(capital);
        economyService.syncDepletionEvents(capital, now);
        log.info("Economy audit [COLONY_INITIALIZED]: userId={}, planetId={}, planetName=\"{}\", credits={}, population={}, starterBuildings={}",
                userId, planetId, sanitizeForLog(capitalName), civ.getCredits(), capital.getPopulation(), starterSet);
        return civ;
    }

    private BuildingType extractBuildingType(String payload) {
        Matcher matcher = BUILDING_TYPE_PATTERN.matcher(payload);
        if (matcher.find()) {
            return BuildingType.valueOf(matcher.group(1));
        }
        throw new IllegalStateException("Invalid BUILDING_COMPLETE payload: " + payload);
    }

    private static String sanitizeForLog(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[\\r\\n\\t]", " ");
    }

    private PlanetSnapshot buildSnapshot(Civilization civ, Planet planet, Instant now) {
        Map<BuildingType, Integer> levels = economyService.loadBuildingLevels(planet.getId());
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());
        PlanetEconomyService.EnergyBalance energy = economyService.calculateEnergyBalance(levels);
        PlanetEconomyService.WorkforceSummary workforce = economyService.calculateWorkforce(planet, levels);
        List<ScheduledEvent> activeEvents = eventRepository.findAllByTargetIdAndStatusOrderByExecuteAtAsc(
                planet.getId(), EventStatus.PENDING);

        return new PlanetSnapshot(
                civ,
                planet,
                planet.getId().equals(civ.getCapitalPlanetId()),
                gameProperties.getAcceleration(),
                resources,
                levels,
                energy,
                workforce,
                activeEvents,
                now
        );
    }

    public record PlanetSnapshot(
            Civilization civilization,
            Planet planet,
            boolean isCapital,
            double acceleration,
            List<PlanetResource> resources,
            Map<BuildingType, Integer> buildingLevels,
            PlanetEconomyService.EnergyBalance energy,
            PlanetEconomyService.WorkforceSummary workforce,
            List<ScheduledEvent> pendingEvents,
            Instant serverNow
    ) {}
}