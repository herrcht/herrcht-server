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

@Service
@Slf4j
public class PlanetEconomyService {

    private static final MathContext MC = new MathContext(16, RoundingMode.HALF_UP);
    private static final BigDecimal SECONDS_PER_HOUR = new BigDecimal("3600");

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

    /**
     * Materializa o estado econômico do planeta até o instante exato targetTime
     * usando a aceleração atual configurada em GameProperties.
     */
    public void materializeUntil(Civilization civilization, Planet planet, Instant targetTime) {
        materializeUntil(civilization, planet, targetTime, gameProperties.getAcceleration());
    }

    /**
     * Materializa o estado econômico do planeta até o instante exato targetTime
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

        Duration elapsed = Duration.between(lastUpdate, targetTime);
        BigDecimal elapsedSeconds = BigDecimal.valueOf(elapsed.getSeconds())
                .add(BigDecimal.valueOf(elapsed.getNano()).divide(BigDecimal.valueOf(1_000_000_000L), MC));
        BigDecimal elapsedHours = elapsedSeconds.divide(SECONDS_PER_HOUR, MC);
        elapsedHours = elapsedHours.multiply(BigDecimal.valueOf(effectiveAcceleration));

        Map<BuildingType, Integer> levels = loadBuildingLevels(planet.getId());
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());
        EnergyBalance energy = calculateEnergyBalance(levels);
        BigDecimal efficiency = BigDecimal.valueOf(energy.efficiency());

        Map<ResourceType, PlanetResource> resourceMap = new EnumMap<>(ResourceType.class);
        for (PlanetResource res : resources) {
            resourceMap.put(res.getResourceType(), res);
            BigDecimal previousAmount = res.getAmount();
            BigDecimal effectiveProduction = res.getProductionPerHour().multiply(efficiency, MC);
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
                log.warn("Economy audit [RESOURCE_DEPLETED]: userId={}, planetId={}, resource={}, previousAmount={}, productionPerHour={}, consumptionPerHour={}, energyEfficiency={}",
                        civilization.getUserId(), planet.getId(), res.getResourceType(),
                        previousAmount, res.getProductionPerHour(), res.getConsumptionPerHour(), efficiency);
            }
        }

        WorkforceSummary workforceBefore = calculateWorkforce(planet, levels);
        BigDecimal creditsEarned = workforceBefore.netCreditsPerHour()
                .multiply(elapsedHours, MC)
                .setScale(4, RoundingMode.HALF_UP);
        if (creditsEarned.compareTo(BigDecimal.ZERO) > 0) {
            civilization.setCredits(civilization.getCredits().add(creditsEarned));
            civilization.setUpdatedAt(targetTime);
        }

        updatePopulationAndMorale(planet, resourceMap, energy, levels, elapsedHours);
        planet.setLastUpdatedAt(targetTime);

        recalculateRates(planet, resources, levels);
        resourceRepository.saveAll(resources);
    }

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

        // Consumo demográfico contínuo
        BigDecimal pop = planet.getPopulation();
        totalCons.merge(ResourceType.FOOD, pop.multiply(rules.getFoodPerCapitaPerHour(), MC), BigDecimal::add);
        totalCons.merge(ResourceType.WATER, pop.multiply(rules.getWaterPerCapitaPerHour(), MC), BigDecimal::add);

        BigDecimal effectiveStorage = totalStorage.max(rules.getMinStorageCapacity()).setScale(4, RoundingMode.HALF_UP);

        for (PlanetResource res : resources) {
            ResourceType type = res.getResourceType();
            res.setProductionPerHour(totalProd.get(type).setScale(4, RoundingMode.HALF_UP));
            res.setConsumptionPerHour(totalCons.get(type).setScale(4, RoundingMode.HALF_UP));
            res.setStorageCapacity(effectiveStorage);
        }
    }

    /**
     * Agenda o próximo evento exato de escassez (RESOURCE_DEPLETED) se algum recurso estiver em déficit,
     * usando a aceleração atual configurada em GameProperties.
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
        BigDecimal efficiency = BigDecimal.valueOf(calculateEnergyBalance(levels).efficiency());
        List<PlanetResource> resources = resourceRepository.findAllByPlanetId(planet.getId());

        Instant earliestDepletion = null;
        ResourceType depletedResource = null;

        for (PlanetResource res : resources) {
            if (res.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal netPerHour = res.getProductionPerHour()
                    .multiply(efficiency, MC)
                    .subtract(res.getConsumptionPerHour(), MC);

            if (netPerHour.compareTo(BigDecimal.ZERO) < 0) {
                BigDecimal rateOutPerSecond = netPerHour.abs().divide(SECONDS_PER_HOUR, MC);
                rateOutPerSecond = rateOutPerSecond.multiply(BigDecimal.valueOf(effectiveAcceleration));
                long secondsUntilZero = res.getAmount().divide(rateOutPerSecond, 0, RoundingMode.CEILING).longValue();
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

        BigDecimal grossCreditsPerHour = employed.multiply(avgCreditPerWorker, MC).setScale(4, RoundingMode.HALF_UP);
        BigDecimal moraleFactor = planet.getMorale().divide(new BigDecimal("100"), MC);
        BigDecimal corruptionFactor = BigDecimal.ONE.subtract(planet.getCorruption(), MC).max(BigDecimal.ZERO);
        BigDecimal netCreditsPerHour = grossCreditsPerHour
                .multiply(moraleFactor, MC)
                .multiply(corruptionFactor, MC)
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

        if (hasFood && hasWater && pop.compareTo(housingCap) < 0) {
            BigDecimal moraleMultiplier = planet.getMorale().divide(new BigDecimal("75"), MC);
            BigDecimal growth = pop.multiply(rules.getBasePopGrowthPerHour(), MC)
                    .multiply(moraleMultiplier, MC)
                    .multiply(elapsedHours, MC);
            pop = pop.add(growth, MC).min(housingCap);
        } else if (!hasFood || !hasWater) {
            BigDecimal loss = pop.multiply(rules.getPopStarvationDecayPerHour(), MC).multiply(elapsedHours, MC);
            pop = pop.subtract(loss, MC).max(rules.getMinPopulation());
        }
        planet.setPopulation(pop.setScale(4, RoundingMode.HALF_UP));

        double morale = calculateWeightedMorale(pop, food, water, energy, workforce, rules);
        planet.setMorale(BigDecimal.valueOf(morale).setScale(2, RoundingMode.HALF_UP));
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

        // Pesos (soma = 1.0)
        double weightEnergy = 0.25;
        double weightFood = 0.30;
        double weightWater = 0.30;
        double weightWorkforce = 0.15;

        double weightedAverage = (energyScore * weightEnergy)
                + (foodScore * weightFood)
                + (waterScore * weightWater)
                + (workforceScore * weightWorkforce);

        return clamp(weightedAverage, 0.0, 100.0);
    }

    private double calculateEnergyScore(EnergyBalance energy) {
        int required = energy.consumption();
        if (required <= 0 || energy.net() >= 0) {
            return 100.0;
        }
        double coverage = (double) energy.production() / (double) required;
        return clamp(coverage, 0.0, 1.0) * 100.0;
    }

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

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}