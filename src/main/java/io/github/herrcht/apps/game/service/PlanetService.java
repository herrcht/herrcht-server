package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.*;
import io.github.herrcht.apps.game.exception.PlanetDomainException;
import io.github.herrcht.apps.game.repository.*;
import io.github.herrcht.apps.shared.config.GameProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Orquestra o ciclo de vida das colônias planetárias:
 * fundação inicial, renomeação, obras de construção e sincronização
 * cronológica de eventos (Lazy Evaluation orientada a eventos).
 */
@Slf4j
@Service
public class PlanetService {

    private static final Pattern BUILDING_TYPE_PATTERN = Pattern.compile("\"buildingType\"\\s*:\\s*\"([A-Z_]+)\"");
    private static final BigDecimal INITIAL_STORAGE_CAPACITY = new BigDecimal("1000");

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

    // =========================================================================
    // 1. Consultas e Ações do Jogador
    // =========================================================================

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
     * Renomeia uma colônia pertencente ao jogador e retorna o estado atualizado do planeta.
     */
    @Transactional
    public PlanetSnapshot renamePlanet(UUID userId, UUID planetId, String newName) {
        Instant now = Instant.now();
        Civilization civ = findCivilizationOrThrow(userId);
        Planet planet = findOwnedPlanetOrThrow(userId, planetId, () ->
                log.warn("Economy audit [PLANET_RENAME_REJECTED]: userId={}, planetId={}, reason={}",
                        userId, planetId, ErrorCode.PLANET_NOT_FOUND.name())
        );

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
     * Inicia a melhoria de uma construção no planeta do jogador (1 fila ativa por planeta).
     */
    @Transactional
    public PlanetSnapshot startBuildingUpgrade(UUID userId, UUID planetId, BuildingType buildingType) {
        Instant now = Instant.now();
        Civilization civ = findCivilizationOrThrow(userId);
        Planet planet = findOwnedPlanetOrThrow(userId, planetId, () ->
                log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, reason={}",
                        userId, planetId, buildingType, ErrorCode.PLANET_NOT_FOUND.name())
        );

        // 1. Processa eventos vencidos e materializa recursos até agora
        synchronizePlanetState(civ, planet, now);

        // 2. Garante que não há outra obra em andamento neste planeta
        if (eventRepository.existsByTargetIdAndEventTypeAndStatus(
                planet.getId(), EventType.BUILDING_COMPLETE, EventStatus.PENDING)) {
            log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, reason={}",
                    userId, planetId, buildingType, ErrorCode.BUILDING_UPGRADE_IN_PROGRESS.name());
            throw new PlanetDomainException(ErrorCode.BUILDING_UPGRADE_IN_PROGRESS);
        }

        // 3. Calcula custos e tempo de obra com base no nível atual e corrupção
        Map<BuildingType, Integer> levels = economyService.loadBuildingLevels(planet.getId());
        int currentLevel = levels.getOrDefault(buildingType, 0);
        int adminLevel = levels.getOrDefault(BuildingType.ADMINISTRATIVE_CENTER, 1);

        BuildingCatalog.BuildingSpec spec = catalog.get(buildingType);
        Map<ResourceType, BigDecimal> resourceCosts = spec.upgradeResourceCosts(currentLevel, planet.getCorruption());
        BigDecimal creditCost = spec.upgradeCreditCost(currentLevel, planet.getCorruption());

        // 4. Valida e debita créditos globais e recursos planetários (incluindo recursos ainda não criados via JIT)
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());
        Map<ResourceType, PlanetResource> resourceByType = indexResourcesByType(resources);

        validateUpgradeCosts(civ, userId, planetId, buildingType, currentLevel + 1,
                creditCost, resourceCosts, resourceByType);
        debitUpgradeCosts(civ, now, creditCost, resourceCosts, resources, resourceByType);

        // 5. Agenda o evento exato de conclusão da obra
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

        log.info("Economy audit [BUILDING_UPGRADE_STARTED]: eventId={}, userId={}, planetId={}, building={}, "
                        + "fromLevel={}, toLevel={}, durationSeconds={}, acceleration={}x, creditCost={}, "
                        + "resourceCosts={}, remainingCredits={}, finishesAt={}",
                eventId, userId, planetId, buildingType, currentLevel, currentLevel + 1,
                durationSeconds, gameProperties.getAcceleration(), creditCost, resourceCosts, civ.getCredits(), finishesAt);

        economyService.syncDepletionEvents(planet, now);
        return buildSnapshot(civ, planet, now);
    }

    // =========================================================================
    // 2. Sincronização e Processamento de Eventos (Lazy Evaluation)
    // =========================================================================

    /**
     * Processa em ordem cronológica todos os eventos vencidos até {@code now}
     * e materializa o estado final usando a aceleração atual do servidor.
     */
    @Transactional
    public void synchronizePlanetState(Civilization civ, Planet planet, Instant now) {
        synchronizePlanetStateWithAcceleration(civ, planet, now, gameProperties.getAcceleration());
    }


    /**
     * Sincroniza o planeta até {@code now} usando um fator de aceleração explícito
     * (utilizado no startup para catch-up de períodos anteriores a mudanças de aceleração).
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
    public void processSingleEvent(Civilization civ, Planet planet, ScheduledEvent event) {
        processSingleEventWithAcceleration(civ, planet, event, gameProperties.getAcceleration());
    }

    @Transactional
    public void processSingleEventWithAcceleration(
            Civilization civ,
            Planet planet,
            ScheduledEvent event,
            double effectiveAcceleration
    ) {
        // Evita reprocessar evento cancelado por outro evento do mesmo planeta no mesmo lote
        ScheduledEvent freshEvent = eventRepository.findById(event.getId()).orElse(null);
        if (freshEvent == null || freshEvent.getStatus() != EventStatus.PENDING) {
            return;
        }

        Instant eventTime = freshEvent.getExecuteAt();
        economyService.materializeUntil(civ, planet, eventTime, effectiveAcceleration);

        if (freshEvent.getEventType() == EventType.BUILDING_COMPLETE) {
            handleBuildingComplete(civ, planet, freshEvent, eventTime);
        } else if (freshEvent.getEventType() == EventType.RESOURCE_DEPLETED) {
            log.info("Economy audit [DEPLETION_EVENT_PROCESSED]: eventId={}, userId={}, planetId={}, payload={}, scheduledFor={}",
                    freshEvent.getId(), civ.getUserId(), planet.getId(), freshEvent.getPayload(), eventTime);
        }

        economyService.recalculateRates(planet);
        freshEvent.setStatus(EventStatus.PROCESSED);
        eventRepository.save(freshEvent);

        civilizationRepository.save(civ);
        planetRepository.save(planet);
        economyService.syncDepletionEvents(planet, eventTime, effectiveAcceleration);
    }

    private void handleBuildingComplete(Civilization civ, Planet planet, ScheduledEvent event, Instant eventTime) {
        BuildingType type = extractBuildingType(event.getPayload());
        PlanetBuilding building = buildingRepository.findByPlanetIdAndBuildingType(planet.getId(), type)
                .orElseGet(() -> new PlanetBuilding(UUID.randomUUID(), planet.getId(), type, 0));

        building.setLevel(building.getLevel() + 1);
        buildingRepository.save(building);

        long lagMs = Math.max(0L, Duration.between(eventTime, Instant.now()).toMillis());
        log.info("Economy audit [BUILDING_COMPLETED]: eventId={}, userId={}, planetId={}, building={}, "
                        + "newLevel={}, scheduledFor={}, lagMs={}",
                event.getId(), civ.getUserId(), planet.getId(), type, building.getLevel(), eventTime, lagMs);
    }

    // =========================================================================
    // 3. Fundação da Colônia Inicial
    // =========================================================================

    /**
     * Funda a civilização inicial do jogador junto com sua colônia capital,
     * utilizando um nome gerado pelo {@link ColonyNameGeneratorService} e
     * aplicando o pacote starter configurado.
     *
     * Recursos avançados como MANUFACTURED_PRODUCTS não são inseridos aqui;
     * eles nascem sob demanda (JIT) quando passam a ser produzidos ou consumidos.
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

        Set<BuildingType> starterSet = resolveStarterBuildings(starter);
        for (BuildingType type : BuildingType.values()) {
            int initialLevel = starterSet.contains(type) ? 1 : 0;
            buildingRepository.save(new PlanetBuilding(UUID.randomUUID(), planetId, type, initialLevel));
        }

        // Apenas os 4 recursos básicos são criados na fundação; os demais surgem JIT via recalculateRates
        resourceRepository.saveAll(List.of(
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                        starter.getFood(), BigDecimal.ZERO, BigDecimal.ZERO, INITIAL_STORAGE_CAPACITY),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                        starter.getWater(), BigDecimal.ZERO, BigDecimal.ZERO, INITIAL_STORAGE_CAPACITY),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MATERIALS,
                        starter.getConstructionMaterials(), BigDecimal.ZERO, BigDecimal.ZERO, INITIAL_STORAGE_CAPACITY),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MINERALS,
                        starter.getMinerals(), BigDecimal.ZERO, BigDecimal.ZERO, INITIAL_STORAGE_CAPACITY)
        ));

        economyService.recalculateRates(capital);
        economyService.syncDepletionEvents(capital, now);

        log.info("Economy audit [COLONY_INITIALIZED]: userId={}, planetId={}, planetName=\"{}\", "
                        + "credits={}, population={}, starterBuildings={}",
                userId, planetId, sanitizeForLog(capitalName), civ.getCredits(), capital.getPopulation(), starterSet);
        return civ;
    }

    private Set<BuildingType> resolveStarterBuildings(GameProperties.StarterConfig starter) {
        Set<BuildingType> starterSet = EnumSet.noneOf(BuildingType.class);
        for (String name : starter.getBuildings()) {
            try {
                starterSet.add(BuildingType.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                log.warn("Configuration warning [INVALID_STARTER_BUILDING]: buildingName={}", name);
            }
        }
        starterSet.add(BuildingType.ADMINISTRATIVE_CENTER);
        return starterSet;
    }

    // =========================================================================
    // 4. Auxiliares de Validação, Débito e Snapshot
    // =========================================================================

    private Civilization findCivilizationOrThrow(UUID userId) {
        return civilizationRepository.findById(userId)
                .orElseThrow(() -> new PlanetDomainException(ErrorCode.CIVILIZATION_NOT_FOUND));
    }

    private Planet findOwnedPlanetOrThrow(UUID userId, UUID planetId, Runnable onMissing) {
        return planetRepository.findByIdAndCivilizationUserId(planetId, userId)
                .orElseThrow(() -> {
                    onMissing.run();
                    return new PlanetDomainException(ErrorCode.PLANET_NOT_FOUND);
                });
    }

    private Map<ResourceType, PlanetResource> indexResourcesByType(List<PlanetResource> resources) {
        Map<ResourceType, PlanetResource> byType = new EnumMap<>(ResourceType.class);
        for (PlanetResource res : resources) {
            byType.put(res.getResourceType(), res);
        }
        return byType;
    }

    /**
     * Valida os créditos e itera sobre os custos exigidos (e não apenas sobre os recursos já
     * existentes no banco) para impedir bypass quando um recurso ainda não foi criado via JIT.
     */
    private void validateUpgradeCosts(Civilization civ,
                                      UUID userId,
                                      UUID planetId,
                                      BuildingType buildingType,
                                      int targetLevel,
                                      BigDecimal creditCost,
                                      Map<ResourceType, BigDecimal> resourceCosts,
                                      Map<ResourceType, PlanetResource> resourceByType) {
        if (civ.getCredits().compareTo(creditCost) < 0) {
            log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, level={}, "
                            + "reason={}, requiredCredits={}, availableCredits={}",
                    userId, planetId, buildingType, targetLevel,
                    ErrorCode.INSUFFICIENT_CREDITS.name(), creditCost, civ.getCredits());
            throw new PlanetDomainException(ErrorCode.INSUFFICIENT_CREDITS);
        }

        for (Map.Entry<ResourceType, BigDecimal> costEntry : resourceCosts.entrySet()) {
            BigDecimal required = costEntry.getValue();
            if (required.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            PlanetResource existing = resourceByType.get(costEntry.getKey());
            BigDecimal available = existing != null ? existing.getAmount() : BigDecimal.ZERO;

            if (available.compareTo(required) < 0) {
                log.warn("Economy audit [BUILDING_UPGRADE_REJECTED]: userId={}, planetId={}, building={}, level={}, "
                                + "reason={}, resource={}, required={}, available={}",
                        userId, planetId, buildingType, targetLevel,
                        ErrorCode.INSUFFICIENT_RESOURCE.name(), costEntry.getKey(), required, available);
                throw new PlanetDomainException(ErrorCode.INSUFFICIENT_RESOURCE);
            }
        }
    }

    private void debitUpgradeCosts(Civilization civ,
                                   Instant now,
                                   BigDecimal creditCost,
                                   Map<ResourceType, BigDecimal> resourceCosts,
                                   List<PlanetResource> resources,
                                   Map<ResourceType, PlanetResource> resourceByType) {
        civ.setCredits(civ.getCredits().subtract(creditCost));
        civ.setUpdatedAt(now);
        civilizationRepository.save(civ);

        for (Map.Entry<ResourceType, BigDecimal> costEntry : resourceCosts.entrySet()) {
            BigDecimal required = costEntry.getValue();
            if (required.compareTo(BigDecimal.ZERO) > 0) {
                PlanetResource res = resourceByType.get(costEntry.getKey());
                res.setAmount(res.getAmount().subtract(required));
            }
        }
        resourceRepository.saveAll(resources);
    }

    private BuildingType extractBuildingType(String payload) {
        Matcher matcher = BUILDING_TYPE_PATTERN.matcher(payload);
        if (matcher.find()) {
            return BuildingType.valueOf(matcher.group(1));
        }
        throw new IllegalStateException("Invalid BUILDING_COMPLETE payload: " + payload);
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n\\t]", " ");
    }

    // =========================================================================
    // 5. Montagem do Snapshot do Planeta
    // =========================================================================

    /**
     * Reúne todos os dados consolidados do planeta em um único snapshot imutável,
     * já com o cálculo da cadeia produtiva em 4 camadas, balanço administrativo
     * e fator global de produção.
     *
     * <p>Evita que a camada web/DTO precise recalcular regras de negócio.</p>
     */
    private PlanetSnapshot buildSnapshot(Civilization civ, Planet planet, Instant now) {
        // 1. Carrega níveis das construções e estoques atuais de recursos
        Map<BuildingType, Integer> levels = economyService.loadBuildingLevels(planet.getId());
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());

        // 2. Calcula energia, administração, força de trabalho e fator global
        PlanetEconomyService.EnergyBalance energy = economyService.calculateEnergyBalance(levels);
        PlanetEconomyService.AdministrativeBalance admin = economyService.calculateAdministrativeBalance(levels);
        PlanetEconomyService.WorkforceSummary workforce = economyService.calculateWorkforce(planet, levels);
        BigDecimal productionFactor = economyService.calculateProductionFactor(planet);

        // 3. Resolve a cadeia produtiva real considerando energia, insumos e estoques atuais
        Map<ResourceType, BigDecimal> currentAmounts = new EnumMap<>(ResourceType.class);
        for (PlanetResource res : resources) {
            currentAmounts.put(res.getResourceType(), res.getAmount());
        }
        PlanetEconomyService.ChainResolution chain = economyService.resolveProductionChain(
                planet,
                levels,
                currentAmounts,
                BigDecimal.valueOf(energy.efficiency()),
                productionFactor
        );

        // 4. Carrega eventos pendentes ordenados cronologicamente
        List<ScheduledEvent> activeEvents = eventRepository
                .findAllByTargetIdAndStatusOrderByExecuteAtAsc(planet.getId(), EventStatus.PENDING);

        return new PlanetSnapshot(
                civ,
                planet,
                planet.getId().equals(civ.getCapitalPlanetId()),
                gameProperties.getAcceleration(),
                productionFactor,
                resources,
                levels,
                energy,
                admin,
                workforce,
                chain,
                activeEvents,
                now
        );
    }

    /**
     * Fotografia completa e consistente do estado econômico de um planeta
     * em um determinado instante ({@code serverNow}).
     */
    public record PlanetSnapshot(
            Civilization civilization,
            Planet planet,
            boolean isCapital,
            double acceleration,
            BigDecimal productionFactor,
            List<PlanetResource> resources,
            Map<BuildingType, Integer> buildingLevels,
            PlanetEconomyService.EnergyBalance energy,
            PlanetEconomyService.AdministrativeBalance administrative,
            PlanetEconomyService.WorkforceSummary workforce,
            PlanetEconomyService.ChainResolution chain,
            List<ScheduledEvent> pendingEvents,
            Instant serverNow
    ) {}
}