package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.*;
import io.github.herrcht.apps.game.repository.PlanetBuildingRepository;
import io.github.herrcht.apps.game.repository.PlanetResourceRepository;
import io.github.herrcht.apps.game.repository.ScheduledEventRepository;
import io.github.herrcht.apps.shared.config.GameProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Motor econômico planetário baseado em Lazy Evaluation orientada a eventos.
 *
 * <p>Responsabilidades principais:</p>
 * <ul>
 *   <li>Resolver a cadeia produtiva em 4 camadas ({@code energia × insumo × fator de produção}).</li>
 *   <li>Atualizar estoques, créditos, população e moral utilizando os pesos de {@link GameProperties}.</li>
 *   <li>Criar recursos avançados sob demanda (JIT) quando passam a ser produzidos ou consumidos.</li>
 *   <li>Agendar o próximo evento exato de escassez ({@code RESOURCE_DEPLETED}) para disparar colapsos parciais.</li>
 * </ul>
 */
@Service
@Slf4j
public class PlanetEconomyService {

    private static final MathContext MC = new MathContext(16, RoundingMode.HALF_UP);
    private static final BigDecimal SECONDS_PER_HOUR = new BigDecimal("3600");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    /**
     * Ordem topológica fixa das camadas da cadeia produtiva (DAG sem ciclos).
     */
    private static final List<BuildingType> PRODUCTION_CHAIN_ORDER = List.of(
            BuildingType.WATER_TREATMENT_PLANT, // Camada 1: WATER
            BuildingType.HYDROPONIC_FARM,       // Camada 2: FOOD (requer WATER)
            BuildingType.MINING_COMPLEX,        // Camada 2: MINERALS (requer WATER)
            BuildingType.MATERIAL_FACTORY,      // Camada 3a: MATERIALS (requer MINERALS, WATER)
            BuildingType.INDUSTRY               // Camada 3b: MANUFACTURED_PRODUCTS (requer MATERIALS, WATER)
    );

    public record EnergyBalance(
            BigDecimal production,
            BigDecimal consumption,
            BigDecimal net,
            double efficiency
    ) {}

    public record WorkforceSummary(
            BigDecimal housingCapacity,
            BigDecimal totalJobSlots,
            BigDecimal employedPopulation,
            double employmentRate,
            BigDecimal grossCreditsPerHour,
            BigDecimal netCreditsPerHour
    ) {}

    /**
     * Resultado consolidado da cadeia produtiva em um instante específico.
     */
    public record ChainResolution(
            Map<ResourceType, BigDecimal> effectiveProductionPerHour,
            Map<ResourceType, BigDecimal> totalConsumptionPerHour,
            Map<ResourceType, BigDecimal> supplyRatios
    ) {}

    /**
     * Balanço administrativo do planeta.
     *
     * <ul>
     *   <li>{@code capacity}: somatória da capacidade administrativa (ex.: {@code ADMINISTRATIVE_CENTER}).</li>
     *   <li>{@code complexity}: somatória da complexidade administrativa das demais construções.</li>
     *   <li>{@code efficiency}: razão {@code clamp(capacity / complexity, 0.0, 1.0)} (1.0 se complexidade == 0).</li>
     * </ul>
     */
    public record AdministrativeBalance(
            BigDecimal capacity,
            BigDecimal complexity,
            BigDecimal efficiency
    ) {}

    private final BuildingCatalog catalog;
    private final PlanetResourceRepository resourceRepository;
    private final PlanetBuildingRepository buildingRepository;
    private final ScheduledEventRepository eventRepository;
    private final GameProperties gameProperties;

    public PlanetEconomyService(GameProperties gameProperties,
                                BuildingCatalog catalog,
                                PlanetResourceRepository resourceRepository,
                                PlanetBuildingRepository buildingRepository,
                                ScheduledEventRepository eventRepository) {
        this.gameProperties = gameProperties;
        this.catalog = catalog;
        this.resourceRepository = resourceRepository;
        this.buildingRepository = buildingRepository;
        this.eventRepository = eventRepository;
    }

    // =========================================================================
    // 1. Materialização (Lazy Evaluation)
    // =========================================================================

    /**
     * Materializa o estado econômico do planeta até {@code targetTime}
     * usando a aceleração atual configurada em {@link GameProperties}.
     */
    public void materializeUntil(Civilization civilization, Planet planet, Instant targetTime) {
        materializeUntil(civilization, planet, targetTime, gameProperties.getAcceleration());
    }

    /**
     * Materializa o estado econômico do planeta até {@code targetTime}
     * aplicando um fator de aceleração explícito (útil no catch-up histórico de startup).
     */
    public void materializeUntil(Civilization civilization,
                                 Planet planet,
                                 Instant targetTime,
                                 double effectiveAcceleration) {
        Instant lastUpdate = planet.getLastUpdatedAt();
        if (!targetTime.isAfter(lastUpdate)) {
            return;
        }

        BigDecimal elapsedHours = calculateElapsedHours(lastUpdate, targetTime, effectiveAcceleration);
        Map<BuildingType, Integer> levels = loadBuildingLevels(planet.getId());
        List<PlanetResource> resources = new ArrayList<>(resourceRepository.findAllByPlanetId(planet.getId()));

        // 1. Atualiza corrupção com base nos níveis atuais antes de calcular o fator de produção
        planet.setCorruption(calculateCorruption(levels));

        // Eficiência energética e fator social/administrativo (base + corrupção + moral)
        EnergyBalance energy = calculateEnergyBalance(levels);
        BigDecimal energyEfficiency = BigDecimal.valueOf(energy.efficiency());
        BigDecimal productionFactor = calculateProductionFactor(planet);

        // Resolve a cadeia produtiva considerando os estoques atuais
        Map<ResourceType, BigDecimal> currentAmounts = indexAmountsByType(resources);
        ChainResolution chain = resolveProductionChain(
                planet, levels, currentAmounts, energyEfficiency, productionFactor
        );

        Map<ResourceType, PlanetResource> resourceMap = applyResourceDeltas(
                civilization, planet, resources, chain, energyEfficiency, productionFactor, elapsedHours
        );

        // Credita a arrecadação líquida gerada pela força de trabalho no período
        WorkforceSummary workforceBefore = calculateWorkforce(planet, levels);
        BigDecimal creditsEarned = workforceBefore.netCreditsPerHour()
                .multiply(elapsedHours, MC)
                .setScale(4, RoundingMode.HALF_UP);
        if (creditsEarned.compareTo(BigDecimal.ZERO) > 0) {
            civilization.setCredits(civilization.getCredits().add(creditsEarned));
            civilization.setUpdatedAt(targetTime);
        }

        // Atualiza população e recalcula a moral ponderada com o estado mais recente
        updatePopulationAndMorale(planet, resourceMap, energy, levels, elapsedHours);
        planet.setLastUpdatedAt(targetTime);

        // Recalcula taxas horárias pós-variação demográfica e persiste recursos
        recalculateRates(planet, resources, levels);
        resourceRepository.saveAll(resources);
    }

    /**
     * Converte o intervalo real entre duas datas em horas de jogo já multiplicadas pela aceleração.
     */
    private BigDecimal calculateElapsedHours(Instant from, Instant to, double effectiveAcceleration) {
        Duration elapsed = Duration.between(from, to);
        BigDecimal elapsedSeconds = BigDecimal.valueOf(elapsed.getSeconds())
                .add(BigDecimal.valueOf(elapsed.getNano()).divide(BigDecimal.valueOf(1_000_000_000L), MC));
        return elapsedSeconds
                .divide(SECONDS_PER_HOUR, MC)
                .multiply(BigDecimal.valueOf(effectiveAcceleration), MC);
    }

    /**
     * Aplica produção efetiva menos consumo sobre cada recurso armazenado, respeitando piso 0 e teto do armazém.
     */
    private Map<ResourceType, PlanetResource> applyResourceDeltas(Civilization civilization,
                                                                  Planet planet,
                                                                  List<PlanetResource> resources,
                                                                  ChainResolution chain,
                                                                  BigDecimal energyEfficiency,
                                                                  BigDecimal productionFactor,
                                                                  BigDecimal elapsedHours) {
        Map<ResourceType, PlanetResource> resourceMap = new EnumMap<>(ResourceType.class);

        for (PlanetResource res : resources) {
            ResourceType type = res.getResourceType();
            resourceMap.put(type, res);
            BigDecimal previousAmount = res.getAmount();

            BigDecimal effectiveProduction = chain.effectiveProductionPerHour()
                    .getOrDefault(type, BigDecimal.ZERO);
            BigDecimal netPerHour = effectiveProduction.subtract(res.getConsumptionPerHour(), MC);
            BigDecimal delta = netPerHour.multiply(elapsedHours, MC);

            BigDecimal updated = previousAmount.add(delta, MC);
            if (updated.compareTo(BigDecimal.ZERO) < 0) {
                updated = BigDecimal.ZERO;
            } else if (updated.compareTo(res.getStorageCapacity()) > 0
                    && previousAmount.compareTo(res.getStorageCapacity()) <= 0) {
                updated = res.getStorageCapacity();
            }
            res.setAmount(updated.setScale(4, RoundingMode.HALF_UP));

            if (previousAmount.compareTo(BigDecimal.ZERO) > 0 && res.getAmount().compareTo(BigDecimal.ZERO) == 0) {
                log.warn("Economy audit [RESOURCE_DEPLETED]: userId={}, planetId={}, resource={}, "
                                + "previousAmount={}, effectiveProductionPerHour={}, consumptionPerHour={}, "
                                + "energyEfficiency={}, productionFactor={}, supplyRatio={}",
                        civilization.getUserId(), planet.getId(), type,
                        previousAmount, effectiveProduction, res.getConsumptionPerHour(),
                        energyEfficiency, productionFactor, chain.supplyRatios().get(type));
            }
        }

        return resourceMap;
    }

    // =========================================================================
    // 2. Resolução da Cadeia Produtiva em 4 Camadas (Colapso Proporcional)
    // =========================================================================

    /**
     * Calcula a produção efetiva por hora de cada recurso respeitando as 4 camadas da cadeia:
     * <ul>
     *   <li>Se o insumo tem estoque ({@code amount > 0}), sua disponibilidade é 1.0 (100%).</li>
     *   <li>Se o insumo está zerado ({@code amount == 0}), sua disponibilidade cai proporcionalmente
     *       para {@code clamp(produçãoEfetiva / consumoTotal, 0.0, 1.0)}.</li>
     *   <li>Para edifícios com múltiplos insumos, o gargalo é o menor fator ({@code min}).</li>
     * </ul>
     */
    public ChainResolution resolveProductionChain(Planet planet,
                                                  Map<BuildingType, Integer> levels,
                                                  Map<ResourceType, BigDecimal> currentAmounts,
                                                  BigDecimal energyEfficiency,
                                                  BigDecimal productionFactor) {
        GameProperties.EconomyRulesConfig rules = gameProperties.getEconomy().getRules();

        Map<ResourceType, BigDecimal> totalCons = new EnumMap<>(ResourceType.class);
        Map<ResourceType, BigDecimal> effectiveProd = new EnumMap<>(ResourceType.class);
        Map<ResourceType, BigDecimal> supplyRatios = new EnumMap<>(ResourceType.class);

        for (ResourceType type : ResourceType.values()) {
            totalCons.put(type, BigDecimal.ZERO);
            effectiveProd.put(type, BigDecimal.ZERO);
            supplyRatios.put(type, BigDecimal.ONE);
        }

        // 1. Consumo total esperado (construções + população)
        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            int level = entry.getValue();
            if (level <= 0) continue;
            BuildingCatalog.BuildingSpec spec = catalog.get(entry.getKey());
            spec.baseConsumptionPerHour().forEach((res, base) ->
                    totalCons.merge(res, spec.scaleLinearExp(base, level), BigDecimal::add));
        }

        BigDecimal pop = planet.getPopulation();
        totalCons.merge(ResourceType.FOOD, pop.multiply(rules.getFoodPerCapitaPerHour(), MC), BigDecimal::add);
        totalCons.merge(ResourceType.WATER, pop.multiply(rules.getWaterPerCapitaPerHour(), MC), BigDecimal::add);

        // 2. Passada única em ordem topológica (Camada 1 -> Camada 2 -> Camada 3a -> Camada 3b)
        for (BuildingType type : PRODUCTION_CHAIN_ORDER) {
            int level = levels.getOrDefault(type, 0);
            if (level <= 0) continue;

            BuildingCatalog.BuildingSpec spec = catalog.get(type);

            BigDecimal inputFactor = BigDecimal.ONE;
            for (ResourceType inputRes : spec.baseConsumptionPerHour().keySet()) {
                BigDecimal ratio = computeSupplyRatio(inputRes, currentAmounts, effectiveProd, totalCons);
                supplyRatios.put(inputRes, ratio);
                inputFactor = inputFactor.min(ratio);
            }

            BigDecimal finalMultiplier = energyEfficiency
                    .multiply(inputFactor, MC)
                    .multiply(productionFactor, MC);

            spec.baseProductionPerHour().forEach((outRes, base) -> {
                BigDecimal baseScaled = spec.scaleLinearExp(base, level);
                BigDecimal produced = baseScaled.multiply(finalMultiplier, MC);
                effectiveProd.merge(outRes, produced, BigDecimal::add);
            });
        }

        // 3. Atualiza também a razão de suprimento dos recursos finais
        for (ResourceType type : ResourceType.values()) {
            supplyRatios.put(type, computeSupplyRatio(type, currentAmounts, effectiveProd, totalCons));
        }

        return new ChainResolution(effectiveProd, totalCons, supplyRatios);
    }

    private BigDecimal computeSupplyRatio(ResourceType res,
                                          Map<ResourceType, BigDecimal> currentAmounts,
                                          Map<ResourceType, BigDecimal> effectiveProd,
                                          Map<ResourceType, BigDecimal> totalCons) {
        BigDecimal stored = currentAmounts.getOrDefault(res, BigDecimal.ZERO);
        if (stored.compareTo(BigDecimal.ZERO) > 0) {
            return BigDecimal.ONE;
        }
        BigDecimal needed = totalCons.getOrDefault(res, BigDecimal.ZERO);
        if (needed.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ONE;
        }
        BigDecimal produced = effectiveProd.getOrDefault(res, BigDecimal.ZERO);
        return clamp(produced.divide(needed, MC), BigDecimal.ZERO, BigDecimal.ONE);
    }

    // =========================================================================
    // 3. Taxas Horárias e Criação JIT de Recursos
    // =========================================================================

    /**
     * Recalcula produção/hora, consumo/hora e capacidade de armazenamento com base nos níveis atuais.
     */
    public void recalculateRates(Planet planet) {
        Map<BuildingType, Integer> levels = loadBuildingLevels(planet.getId());
        planet.setCorruption(calculateCorruption(levels));
        List<PlanetResource> resources = new ArrayList<>(resourceRepository.findAllByPlanetId(planet.getId()));
        recalculateRates(planet, resources, levels);
        resourceRepository.saveAll(resources);
    }

    private void recalculateRates(Planet planet, List<PlanetResource> resources, Map<BuildingType, Integer> levels) {
        GameProperties.EconomyRulesConfig rules = gameProperties.getEconomy().getRules();

        BigDecimal totalStorage = BigDecimal.ZERO;
        Map<ResourceType, BigDecimal> totalProd = new EnumMap<>(ResourceType.class);
        Map<ResourceType, BigDecimal> totalCons = new EnumMap<>(ResourceType.class);

        for (ResourceType type : ResourceType.values()) {
            totalProd.put(type, BigDecimal.ZERO);
            totalCons.put(type, BigDecimal.ZERO);
        }

        // Soma bônus de estoque, produção e consumo de cada construção ativa
        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            int level = entry.getValue();
            if (level <= 0) continue;

            BuildingCatalog.BuildingSpec spec = catalog.get(entry.getKey());
            totalStorage = totalStorage.add(spec.scaleLinearExp(spec.baseStorageBonus(), level));

            spec.baseProductionPerHour().forEach((res, base) ->
                    totalProd.merge(res, spec.scaleLinearExp(base, level), BigDecimal::add));
            spec.baseConsumptionPerHour().forEach((res, base) ->
                    totalCons.merge(res, spec.scaleLinearExp(base, level), BigDecimal::add));
        }

        // Soma consumo demográfico contínuo de comida e água
        BigDecimal pop = planet.getPopulation();
        totalCons.merge(ResourceType.FOOD, pop.multiply(rules.getFoodPerCapitaPerHour(), MC), BigDecimal::add);
        totalCons.merge(ResourceType.WATER, pop.multiply(rules.getWaterPerCapitaPerHour(), MC), BigDecimal::add);

        BigDecimal effectiveStorage = totalStorage
                .max(rules.getMinStorageCapacity())
                .setScale(4, RoundingMode.HALF_UP);

        Map<ResourceType, PlanetResource> existingByType = new EnumMap<>(ResourceType.class);
        for (PlanetResource res : resources) {
            existingByType.put(res.getResourceType(), res);
        }

        // Criação JIT: insere o recurso apenas quando passar a ter produção ou consumo > 0
        for (ResourceType type : ResourceType.values()) {
            BigDecimal prod = totalProd.get(type);
            BigDecimal cons = totalCons.get(type);
            boolean active = prod.compareTo(BigDecimal.ZERO) > 0 || cons.compareTo(BigDecimal.ZERO) > 0;

            PlanetResource res = existingByType.get(type);
            if (res == null && active) {
                res = new PlanetResource(
                        UUID.randomUUID(),
                        planet.getId(),
                        type,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        effectiveStorage
                );
                resources.add(res);
                existingByType.put(type, res);
            }

            if (res != null) {
                res.setProductionPerHour(prod.setScale(4, RoundingMode.HALF_UP));
                res.setConsumptionPerHour(cons.setScale(4, RoundingMode.HALF_UP));
                res.setStorageCapacity(effectiveStorage);
            }
        }
    }

    // =========================================================================
    // 4. Agendamento Exato de Escassez (RESOURCE_DEPLETED)
    // =========================================================================

    /**
     * Agenda o próximo evento exato de escassez (RESOURCE_DEPLETED) se algum recurso estiver em déficit,
     * usando a aceleração atual configurada em {@link GameProperties}.
     */
    public void syncDepletionEvents(Planet planet, Instant now) {
        syncDepletionEvents(planet, now, gameProperties.getAcceleration());
    }

    /**
     * Agenda o próximo evento exato de escassez (RESOURCE_DEPLETED) aplicando um fator de aceleração explícito.
     */
    public void syncDepletionEvents(Planet planet, Instant now, double effectiveAcceleration) {
        List<ScheduledEvent> pending = eventRepository.findAllByTargetIdAndStatusOrderByExecuteAtAsc(
                planet.getId(), EventStatus.PENDING);

        for (ScheduledEvent event : pending) {
            if (event.getEventType() == EventType.RESOURCE_DEPLETED) {
                event.setStatus(EventStatus.CANCELLED);
                eventRepository.save(event);
            }
        }

        Map<BuildingType, Integer> levels = loadBuildingLevels(planet.getId());
        BigDecimal energyEfficiency = BigDecimal.valueOf(calculateEnergyBalance(levels).efficiency());
        BigDecimal productionFactor = calculateProductionFactor(planet);
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());

        Map<ResourceType, BigDecimal> currentAmounts = indexAmountsByType(resources);
        ChainResolution chain = resolveProductionChain(
                planet, levels, currentAmounts, energyEfficiency, productionFactor
        );

        Instant earliestDepletion = null;
        ResourceType depletedResource = null;

        for (PlanetResource res : resources) {
            if (res.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal effectiveProduction = chain.effectiveProductionPerHour()
                    .getOrDefault(res.getResourceType(), BigDecimal.ZERO);
            BigDecimal netPerHour = effectiveProduction.subtract(res.getConsumptionPerHour(), MC);

            if (netPerHour.compareTo(BigDecimal.ZERO) < 0) {
                BigDecimal rateOutPerSecond = netPerHour.abs()
                        .divide(SECONDS_PER_HOUR, MC)
                        .multiply(BigDecimal.valueOf(effectiveAcceleration), MC);
                long secondsUntilZero = res.getAmount()
                        .divide(rateOutPerSecond, 0, RoundingMode.CEILING)
                        .longValue();
                Instant candidate = now.plusSeconds(Math.max(1L, secondsUntilZero));

                if (earliestDepletion == null || candidate.isBefore(earliestDepletion)) {
                    earliestDepletion = candidate;
                    depletedResource = res.getResourceType();
                }
            }
        }

        if (earliestDepletion != null && depletedResource != null) {
            String payload = "{\"resourceType\":\"" + depletedResource.name() + "\"}";
            eventRepository.save(new ScheduledEvent(
                    UUID.randomUUID(),
                    planet.getId(),
                    EventType.RESOURCE_DEPLETED,
                    payload,
                    earliestDepletion,
                    now
            ));
        }
    }

    // =========================================================================
    // 5. Energia (sem piso mínimo), Força de Trabalho e Fator de Produção
    // =========================================================================

    public EnergyBalance calculateEnergyBalance(Map<BuildingType, Integer> levels) {
        BigDecimal prod = BigDecimal.ZERO;
        BigDecimal cons = BigDecimal.ZERO;

        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            int level = entry.getValue();
            if (level <= 0) continue;

            BuildingCatalog.BuildingSpec spec = catalog.get(entry.getKey());
            prod = prod.add(spec.scaleEnergy(spec.baseEnergyProduction(), level), MC);
            cons = cons.add(spec.scaleEnergy(spec.baseEnergyConsumption(), level), MC);
        }

        BigDecimal net = prod.subtract(cons, MC);
        double efficiency = 1.0;
        if (net.compareTo(BigDecimal.ZERO) < 0 && cons.compareTo(BigDecimal.ZERO) > 0) {
            // Sem piso artificial: se prod == 0, efficiency == 0.0 (paralisação total)
            efficiency = clamp(prod.divide(cons, MC).doubleValue(), 0.0, 1.0);
        }

        return new EnergyBalance(
                prod.setScale(4, RoundingMode.HALF_UP),
                cons.setScale(4, RoundingMode.HALF_UP),
                net.setScale(4, RoundingMode.HALF_UP),
                efficiency
        );
    }

    public WorkforceSummary calculateWorkforce(Planet planet, Map<BuildingType, Integer> levels) {
        BigDecimal housing = BigDecimal.ZERO;
        BigDecimal totalSlots = BigDecimal.ZERO;
        BigDecimal weightedRateSum = BigDecimal.ZERO;

        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            int level = entry.getValue();
            if (level <= 0) continue;

            BuildingCatalog.BuildingSpec spec = catalog.get(entry.getKey());
            housing = housing.add(spec.scaleLinearExp(spec.baseHousingBonus(), level));

            BigDecimal slots = spec.scaleLinearExp(spec.baseJobSlots(), level);
            if (slots.compareTo(BigDecimal.ZERO) > 0) {
                totalSlots = totalSlots.add(slots);
                weightedRateSum = weightedRateSum.add(slots.multiply(spec.creditPerWorkerPerHour(), MC));
            }
        }

        BigDecimal pop = planet.getPopulation();
        BigDecimal employed = pop.min(totalSlots);
        double employmentRate = pop.compareTo(BigDecimal.ZERO) > 0
                ? employed.divide(pop, MC).doubleValue()
                : 1.0;

        BigDecimal avgCreditPerWorker = totalSlots.compareTo(BigDecimal.ZERO) > 0
                ? weightedRateSum.divide(totalSlots, MC)
                : BigDecimal.ZERO;

        BigDecimal grossCreditsPerHour = employed
                .multiply(avgCreditPerWorker, MC)
                .setScale(4, RoundingMode.HALF_UP);

        // Aplica o mesmo fator fragmentado: 50% base + 25% ausência de corrupção + 25% moral
        BigDecimal productionFactor = calculateProductionFactor(planet);
        BigDecimal netCreditsPerHour = grossCreditsPerHour
                .multiply(productionFactor, MC)
                .setScale(4, RoundingMode.HALF_UP);

        return new WorkforceSummary(
                housing.setScale(4, RoundingMode.HALF_UP),
                totalSlots.setScale(4, RoundingMode.HALF_UP),
                employed.setScale(4, RoundingMode.HALF_UP),
                employmentRate,
                grossCreditsPerHour,
                netCreditsPerHour
        );
    }

    /**
     * Calcula o fator global de produção usando os pesos configurados em {@link GameProperties}.
     * Por padrão: 50% base + 25% ausência de corrupção + 25% moral.
     */
    public BigDecimal calculateProductionFactor(Planet planet) {
        GameProperties.ProductionFactorConfig pf = gameProperties.getEconomy().getRules().getProductionFactor();

        BigDecimal corruption = planet.getCorruption() != null ? planet.getCorruption() : BigDecimal.ZERO;
        BigDecimal absenceOfCorruption = clamp(BigDecimal.ONE.subtract(corruption, MC), BigDecimal.ZERO, BigDecimal.ONE);
        BigDecimal corruptionPart = pf.getCorruptionWeight().multiply(absenceOfCorruption, MC);

        BigDecimal morale = planet.getMorale() != null ? planet.getMorale() : BigDecimal.ZERO;
        BigDecimal moraleRatio = clamp(morale.divide(ONE_HUNDRED, MC), BigDecimal.ZERO, BigDecimal.ONE);
        BigDecimal moralePart = pf.getMoraleWeight().multiply(moraleRatio, MC);

        return pf.getBase().add(corruptionPart, MC).add(moralePart, MC);
    }

    // =========================================================================
    // 6. População e Moral (Média Ponderada configurável via GameProperties)
    // =========================================================================

    private void updatePopulationAndMorale(Planet planet,
                                           Map<ResourceType, PlanetResource> resourceMap,
                                           EnergyBalance energy,
                                           Map<BuildingType, Integer> levels,
                                           BigDecimal elapsedHours) {
        GameProperties.EconomyRulesConfig rules = gameProperties.getEconomy().getRules();

        PlanetResource food = resourceMap.get(ResourceType.FOOD);
        PlanetResource water = resourceMap.get(ResourceType.WATER);
        boolean hasFood = food != null && food.getAmount().compareTo(BigDecimal.ZERO) > 0;
        boolean hasWater = water != null && water.getAmount().compareTo(BigDecimal.ZERO) > 0;

        WorkforceSummary workforce = calculateWorkforce(planet, levels);
        BigDecimal housingCap = workforce.housingCapacity();
        BigDecimal pop = planet.getPopulation();

        // Crescimento ou decaimento demográfico
        if (hasFood && hasWater && pop.compareTo(housingCap) < 0) {
            BigDecimal moraleMultiplier = planet.getMorale().divide(rules.getMoraleGrowthDivisor(), MC);
            BigDecimal growth = pop.multiply(rules.getBasePopGrowthPerHour(), MC)
                    .multiply(moraleMultiplier, MC)
                    .multiply(elapsedHours, MC);
            pop = pop.add(growth, MC).min(housingCap);
        } else if (!hasFood || !hasWater) {
            BigDecimal loss = pop.multiply(rules.getPopStarvationDecayPerHour(), MC)
                    .multiply(elapsedHours, MC);
            pop = pop.subtract(loss, MC).max(rules.getMinPopulation());
        }
        planet.setPopulation(pop.setScale(4, RoundingMode.HALF_UP));

        // Recalcula a moral como média ponderada de 4 notas (0 a 100 cada)
        double morale = calculateWeightedMorale(pop, food, water, energy, workforce, rules);
        planet.setMorale(BigDecimal.valueOf(morale).setScale(2, RoundingMode.HALF_UP));
    }

    /**
     * Calcula a moral do planeta (0 a 100) como média ponderada de 4 pilares:
     */
    private double calculateWeightedMorale(BigDecimal population,
                                           PlanetResource food,
                                           PlanetResource water,
                                           EnergyBalance energy,
                                           WorkforceSummary workforce,
                                           GameProperties.EconomyRulesConfig rules) {
        double energyScore = calculateEnergyScore(energy);

        BigDecimal foodNeeded = population.multiply(rules.getFoodPerCapitaPerHour(), MC);
        double foodScore = calculateStoredResourceScore(food, foodNeeded);

        BigDecimal waterNeeded = population.multiply(rules.getWaterPerCapitaPerHour(), MC);
        double waterScore = calculateStoredResourceScore(water, waterNeeded);

        double workforceScore = clamp(workforce.employmentRate(), 0.0, 1.0) * 100.0;

        GameProperties.MoraleWeightsConfig weights = rules.getMoraleWeights();
        double weightedAverage = (energyScore * weights.getEnergy())
                + (foodScore * weights.getFood())
                + (waterScore * weights.getWater())
                + (workforceScore * weights.getWorkforce());

        return clamp(weightedAverage, 0.0, 100.0);
    }

    private double calculateEnergyScore(EnergyBalance energy) {
        BigDecimal required = energy.consumption();
        if (required.compareTo(BigDecimal.ZERO) <= 0 || energy.net().compareTo(BigDecimal.ZERO) >= 0) {
            return 100.0;
        }
        double coverage = energy.production().divide(required, MC).doubleValue();
        return clamp(coverage, 0.0, 1.0) * 100.0;
    }

    /**
     * Nota de recurso armazenado (0 a 100): compara o estoque disponível
     * com a quantidade necessária para sustentar a população por hora.
     */
    private double calculateStoredResourceScore(PlanetResource resource, BigDecimal requiredToSustainPop) {
        if (requiredToSustainPop == null || requiredToSustainPop.compareTo(BigDecimal.ZERO) <= 0) {
            return 100.0;
        }
        BigDecimal stored = (resource != null && resource.getAmount() != null)
                ? resource.getAmount()
                : BigDecimal.ZERO;

        double coverage = stored.divide(requiredToSustainPop, MC).doubleValue();
        return clamp(coverage, 0.0, 1.0) * 100.0;
    }

    // =========================================================================
    // 7. Utilitários
    // =========================================================================

    /**
     * Calcula a capacidade administrativa total, a complexidade total e a
     * eficiência administrativa do planeta (entre 0.0 e 1.0).
     */
    public AdministrativeBalance calculateAdministrativeBalance(Map<BuildingType, Integer> levels) {
        BigDecimal totalCapacity = BigDecimal.ZERO;
        BigDecimal totalComplexity = BigDecimal.ZERO;

        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            int level = entry.getValue();
            if (level <= 0) continue;

            BuildingCatalog.BuildingSpec spec = catalog.get(entry.getKey());
            totalCapacity = totalCapacity.add(spec.scaleAdmin(spec.baseAdminCapacity(), level), MC);
            totalComplexity = totalComplexity.add(spec.scaleAdmin(spec.baseAdminComplexity(), level), MC);
        }

        BigDecimal efficiency = BigDecimal.ONE;
        if (totalComplexity.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal ratio = totalCapacity.divide(totalComplexity, MC);
            efficiency = clamp(ratio, BigDecimal.ZERO, BigDecimal.ONE);
        }

        return new AdministrativeBalance(
                totalCapacity.setScale(4, RoundingMode.HALF_UP),
                totalComplexity.setScale(4, RoundingMode.HALF_UP),
                efficiency.setScale(4, RoundingMode.HALF_UP)
        );
    }

    /**
     * Calcula a corrupção do planeta.
     *
     * <p>Por enquanto, definida de forma inversamente proporcional à eficiência
     * administrativa ({@code 1.0 - eficiência}). Quanto maior a eficiência,
     * menor a corrupção e maior o bônus em {@link #calculateProductionFactor(Planet)}.</p>
     */
    public BigDecimal calculateCorruption(Map<BuildingType, Integer> levels) {
        BigDecimal adminEfficiency = calculateAdministrativeBalance(levels).efficiency();
        return clamp(BigDecimal.ONE.subtract(adminEfficiency, MC), BigDecimal.ZERO, BigDecimal.ONE)
                .setScale(4, RoundingMode.HALF_UP);
    }

    public Map<BuildingType, Integer> loadBuildingLevels(UUID planetId) {
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        for (BuildingType type : BuildingType.values()) {
            levels.put(type, 0);
        }
        for (PlanetBuilding b : buildingRepository.findAllByPlanetId(planetId)) {
            levels.put(b.getBuildingType(), b.getLevel());
        }
        return levels;
    }

    private static Map<ResourceType, BigDecimal> indexAmountsByType(List<PlanetResource> resources) {
        Map<ResourceType, BigDecimal> amounts = new EnumMap<>(ResourceType.class);
        for (PlanetResource res : resources) {
            amounts.put(res.getResourceType(), res.getAmount());
        }
        return amounts;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max) {
        return value.max(min).min(max);
    }
}