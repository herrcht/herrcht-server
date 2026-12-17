package io.github.herrcht.game.service;

import io.github.herrcht.game.domain.*;
import io.github.herrcht.game.repository.PlanetBuildingRepository;
import io.github.herrcht.game.repository.PlanetResourceRepository;
import io.github.herrcht.game.repository.ScheduledEventRepository;
import io.github.herrcht.shared.config.GameProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Motor econômico planetário baseado em Lazy Evaluation.
 * Calcula produção, consumo, energia, força de trabalho, população, moral e
 * agenda eventos exatos de escassez (RESOURCE_DEPLETED) sem depender de ticks periódicos.
 */
@Service
@Slf4j
public class PlanetEconomyService {

    private static final MathContext MC = new MathContext(16, RoundingMode.HALF_UP);
    private static final BigDecimal SECONDS_PER_HOUR = new BigDecimal("3600");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal MORALE_GROWTH_DIVISOR = new BigDecimal("75");

    // --- Pesos da média ponderada da moral (soma = 1.0) ---
    private static final double MORALE_WEIGHT_ENERGY = 0.25;
    private static final double MORALE_WEIGHT_FOOD = 0.30;
    private static final double MORALE_WEIGHT_WATER = 0.30;
    private static final double MORALE_WEIGHT_WORKFORCE = 0.15;

    // --- Fragmentação do fator de produção (soma = 1.0) ---
    // Piso de 50% evita "espiral da morte"; corrupção 100% remove apenas 25% da produção
    // (mantendo intactas as penalidades de custo e tempo de obra).
    private static final BigDecimal PROD_FACTOR_BASE = new BigDecimal("0.50");
    private static final BigDecimal PROD_FACTOR_CORRUPTION_WEIGHT = new BigDecimal("0.25");
    private static final BigDecimal PROD_FACTOR_MORALE_WEIGHT = new BigDecimal("0.25");

    public record EnergyBalance(int production, int consumption, int net, double efficiency) {}

    public record WorkforceSummary(
            BigDecimal housingCapacity,
            BigDecimal totalJobSlots,
            BigDecimal employedPopulation,
            double employmentRate,
            BigDecimal grossCreditsPerHour,
            BigDecimal netCreditsPerHour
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
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());

        // Eficiência energética e fator social/administrativo (base + corrupção + moral)
        EnergyBalance energy = calculateEnergyBalance(levels);
        BigDecimal energyEfficiency = BigDecimal.valueOf(energy.efficiency());
        BigDecimal productionFactor = calculateProductionFactor(planet);

        // Atualiza estoques dos recursos físicos
        Map<ResourceType, PlanetResource> resourceMap = applyResourceDeltas(
                civilization, planet, resources, energyEfficiency, productionFactor, elapsedHours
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
                                                                  BigDecimal energyEfficiency,
                                                                  BigDecimal productionFactor,
                                                                  BigDecimal elapsedHours) {
        Map<ResourceType, PlanetResource> resourceMap = new EnumMap<>(ResourceType.class);

        for (PlanetResource res : resources) {
            resourceMap.put(res.getResourceType(), res);
            BigDecimal previousAmount = res.getAmount();

            BigDecimal effectiveProduction = res.getProductionPerHour()
                    .multiply(energyEfficiency, MC)
                    .multiply(productionFactor, MC);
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
                                + "previousAmount={}, productionPerHour={}, consumptionPerHour={}, "
                                + "energyEfficiency={}, productionFactor={}",
                        civilization.getUserId(), planet.getId(), res.getResourceType(),
                        previousAmount, res.getProductionPerHour(), res.getConsumptionPerHour(),
                        energyEfficiency, productionFactor);
            }
        }

        return resourceMap;
    }

    // =========================================================================
    // 2. Taxas Horárias e Armazenamento
    // =========================================================================

    /**
     * Recalcula produção/hora, consumo/hora e capacidade de armazenamento com base nos níveis atuais.
     */
    public void recalculateRates(Planet planet) {
        Map<BuildingType, Integer> levels = loadBuildingLevels(planet.getId());
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());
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

        for (PlanetResource res : resources) {
            ResourceType type = res.getResourceType();
            res.setProductionPerHour(totalProd.get(type).setScale(4, RoundingMode.HALF_UP));
            res.setConsumptionPerHour(totalCons.get(type).setScale(4, RoundingMode.HALF_UP));
            res.setStorageCapacity(effectiveStorage);
        }
    }

    // =========================================================================
    // 3. Agendamento Exato de Escassez (RESOURCE_DEPLETED)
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

        Instant earliestDepletion = null;
        ResourceType depletedResource = null;

        for (PlanetResource res : resources) {
            if (res.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal effectiveProduction = res.getProductionPerHour()
                    .multiply(energyEfficiency, MC)
                    .multiply(productionFactor, MC);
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
    // 4. Energia, Força de Trabalho e Fator de Produção
    // =========================================================================

    public EnergyBalance calculateEnergyBalance(Map<BuildingType, Integer> levels) {
        double minEfficiency = gameProperties.getEconomy().getRules().getMinEnergyEfficiency();
        int prod = 0;
        int cons = 0;

        for (Map.Entry<BuildingType, Integer> entry : levels.entrySet()) {
            int level = entry.getValue();
            if (level <= 0) continue;

            BuildingCatalog.BuildingSpec spec = catalog.get(entry.getKey());
            prod += spec.scaleEnergy(spec.baseEnergyProduction(), level);
            cons += spec.scaleEnergy(spec.baseEnergyConsumption(), level);
        }

        int net = prod - cons;
        double efficiency = 1.0;
        if (net < 0 && cons > 0) {
            efficiency = Math.max(minEfficiency, (double) prod / (double) cons);
        }

        return new EnergyBalance(prod, cons, net, efficiency);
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
     * Calcula o multiplicador global de produção do planeta (intervalo [0.50, 1.00]):
     * <ul>
     *   <li>50% base fixa (garante piso mínimo mesmo em colapso total);</li>
     *   <li>25% proporcional à ausência de corrupção (1 - corrupção);</li>
     *   <li>25% proporcional à moral atual (moral / 100).</li>
     * </ul>
     */
    private BigDecimal calculateProductionFactor(Planet planet) {
        BigDecimal corruption = planet.getCorruption() != null ? planet.getCorruption() : BigDecimal.ZERO;
        BigDecimal absenceOfCorruption = clamp(BigDecimal.ONE.subtract(corruption, MC), BigDecimal.ZERO, BigDecimal.ONE);
        BigDecimal corruptionPart = PROD_FACTOR_CORRUPTION_WEIGHT.multiply(absenceOfCorruption, MC);

        BigDecimal morale = planet.getMorale() != null ? planet.getMorale() : BigDecimal.ZERO;
        BigDecimal moraleRatio = clamp(morale.divide(ONE_HUNDRED, MC), BigDecimal.ZERO, BigDecimal.ONE);
        BigDecimal moralePart = PROD_FACTOR_MORALE_WEIGHT.multiply(moraleRatio, MC);

        return PROD_FACTOR_BASE.add(corruptionPart, MC).add(moralePart, MC);
    }

    // =========================================================================
    // 5. População e Moral (Média Ponderada)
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
            BigDecimal moraleMultiplier = planet.getMorale().divide(MORALE_GROWTH_DIVISOR, MC);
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
     * <ol>
     *   <li>Energia (25%): cobertura da produção sobre o consumo necessário;</li>
     *   <li>Comida (30%): estoque atual em relação à necessidade horária da população;</li>
     *   <li>Água (30%): estoque atual em relação à necessidade horária da população;</li>
     *   <li>Emprego (15%): taxa de ocupação das vagas pela população.</li>
     * </ol>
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

        double weightedAverage = (energyScore * MORALE_WEIGHT_ENERGY)
                + (foodScore * MORALE_WEIGHT_FOOD)
                + (waterScore * MORALE_WEIGHT_WATER)
                + (workforceScore * MORALE_WEIGHT_WORKFORCE);

        return clamp(weightedAverage, 0.0, 100.0);
    }

    /**
     * Nota energética (0 a 100): 100 se não há consumo ou se o saldo for positivo/nulo;
     * em déficit, proporcional ao percentual da demanda atendida.
     */
    private double calculateEnergyScore(EnergyBalance energy) {
        int required = energy.consumption();
        if (required <= 0 || energy.net() >= 0) {
            return 100.0;
        }
        double coverage = (double) energy.production() / (double) required;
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
    // 6. Utilitários
    // =========================================================================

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

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max) {
        return value.max(min).min(max);
    }
}