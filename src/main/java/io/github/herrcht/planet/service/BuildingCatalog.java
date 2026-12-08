package io.github.herrcht.planet.service;

import io.github.herrcht.planet.domain.BuildingType;
import io.github.herrcht.planet.domain.ResourceType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class BuildingCatalog {

    public record BuildingSpec(
            BuildingType type,
            Map<ResourceType, BigDecimal> baseResourceCosts,
            BigDecimal baseCreditCost,
            int baseBuildSeconds,
            double costMultiplier,
            double timeMultiplier,
            int baseEnergyProduction,
            int baseEnergyConsumption,
            Map<ResourceType, BigDecimal> baseProductionPerHour,
            Map<ResourceType, BigDecimal> baseConsumptionPerHour,
            BigDecimal baseStorageBonus,
            BigDecimal baseHousingBonus,
            BigDecimal baseJobSlots,
            BigDecimal creditPerWorkerPerHour
    ) {
        public BigDecimal scaleLinearExp(BigDecimal base, int level) {
            if (level <= 0 || base.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ZERO;
            }
            double factor = level * Math.pow(1.12, level - 1);
            return base.multiply(BigDecimal.valueOf(factor)).setScale(4, RoundingMode.HALF_UP);
        }

        public int scaleEnergy(int base, int level) {
            if (level <= 0 || base == 0) {
                return 0;
            }
            return (int) Math.round(base * level * Math.pow(1.12, level - 1));
        }

        public Map<ResourceType, BigDecimal> upgradeResourceCosts(int currentLevel, BigDecimal corruptionRate) {
            double levelFactor = Math.pow(costMultiplier, currentLevel);
            BigDecimal corruptionFactor = BigDecimal.ONE.add(corruptionRate);
            Map<ResourceType, BigDecimal> result = new EnumMap<>(ResourceType.class);
            baseResourceCosts.forEach((res, base) -> {
                BigDecimal scaled = base
                        .multiply(BigDecimal.valueOf(levelFactor))
                        .multiply(corruptionFactor)
                        .setScale(0, RoundingMode.CEILING);
                result.put(res, scaled);
            });
            return result;
        }

        public BigDecimal upgradeCreditCost(int currentLevel, BigDecimal corruptionRate) {
            double levelFactor = Math.pow(costMultiplier, currentLevel);
            BigDecimal corruptionFactor = BigDecimal.ONE.add(corruptionRate);
            return baseCreditCost
                    .multiply(BigDecimal.valueOf(levelFactor))
                    .multiply(corruptionFactor)
                    .setScale(0, RoundingMode.CEILING);
        }

        public long upgradeDurationSeconds(int currentLevel, int adminCenterLevel,
                                           BigDecimal corruptionRate, double acceleration) {
            double rawSeconds = baseBuildSeconds * Math.pow(timeMultiplier, currentLevel);
            double adminSpeedBonus = 1.0 + (0.08 * Math.max(0, adminCenterLevel));
            double corruptionPenalty = 1.0 + corruptionRate.doubleValue();
            double accelerated = ((rawSeconds / adminSpeedBonus) * corruptionPenalty) / acceleration;
            return Math.max(3L, (long) Math.ceil(accelerated));
        }
    }

    private final Map<BuildingType, BuildingSpec> specs = new EnumMap<>(BuildingType.class);

    public BuildingCatalog() {
        register(new BuildingSpec(
                BuildingType.ADMINISTRATIVE_CENTER,
                costs(120, 40), bd(100), 30, 1.50, 1.40,
                0, 5,
                Map.of(), Map.of(),
                bd(1000), BigDecimal.ZERO, bd(50), bd("0.15")
        ));
        register(new BuildingSpec(
                BuildingType.HOUSING,
                costs(60, 10), bd(40), 20, 1.42, 1.32,
                0, 4,
                Map.of(), Map.of(),
                BigDecimal.ZERO, bd(250), BigDecimal.ZERO, BigDecimal.ZERO
        ));
        register(new BuildingSpec(
                BuildingType.POWER_PLANT,
                costs(70, 30), bd(50), 25, 1.45, 1.35,
                40, 0,
                Map.of(), Map.of(),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        ));
        register(new BuildingSpec(
                BuildingType.WATER_TREATMENT_PLANT,
                costs(65, 20), bd(45), 25, 1.45, 1.35,
                0, 6,
                Map.of(ResourceType.WATER, bd(60)), Map.of(),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        ));
        register(new BuildingSpec(
                BuildingType.HYDROPONIC_FARM,
                costs(75, 15), bd(50), 25, 1.45, 1.35,
                0, 6,
                Map.of(ResourceType.FOOD, bd(60)), Map.of(ResourceType.WATER, bd(15)),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        ));
        register(new BuildingSpec(
                BuildingType.MINING_COMPLEX,
                costs(80, 25), bd(60), 30, 1.45, 1.35,
                0, 8,
                Map.of(ResourceType.MINERALS, bd(55)), Map.of(),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        ));
        register(new BuildingSpec(
                BuildingType.MATERIAL_FACTORY,
                costs(90, 35), bd(70), 30, 1.45, 1.35,
                0, 10,
                Map.of(ResourceType.CONSTRUCTION_MATERIALS, bd(45)), Map.of(ResourceType.MINERALS, bd(20)),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        ));
        register(new BuildingSpec(
                BuildingType.WAREHOUSE,
                costs(85, 20), bd(50), 25, 1.48, 1.30,
                0, 2,
                Map.of(), Map.of(),
                bd(1500), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
        ));
        register(new BuildingSpec(
                BuildingType.MARKET,
                costs(100, 20), bd(120), 35, 1.48, 1.35,
                0, 6,
                Map.of(), Map.of(ResourceType.FOOD, bd(8), ResourceType.WATER, bd(8)),
                BigDecimal.ZERO, BigDecimal.ZERO, bd(120), bd("0.25")
        ));
        register(new BuildingSpec(
                BuildingType.INDUSTRY,
                costs(140, 60), bd(150), 45, 1.50, 1.38,
                0, 14,
                Map.of(), Map.of(ResourceType.MINERALS, bd(15)),
                BigDecimal.ZERO, BigDecimal.ZERO, bd(200), bd("0.45")
        ));
    }

    private void register(BuildingSpec spec) {
        specs.put(spec.type(), spec);
    }

    public BuildingSpec get(BuildingType type) {
        return specs.get(type);
    }

    public Map<BuildingType, BuildingSpec> all() {
        return Map.copyOf(specs);
    }

    private static BigDecimal bd(int val) {
        return BigDecimal.valueOf(val);
    }

    private static BigDecimal bd(String val) {
        return new BigDecimal(val);
    }

    private static Map<ResourceType, BigDecimal> costs(int constructionMaterials, int minerals) {
        Map<ResourceType, BigDecimal> map = new EnumMap<>(ResourceType.class);
        if (constructionMaterials > 0) {
            map.put(ResourceType.CONSTRUCTION_MATERIALS, bd(constructionMaterials));
        }
        if (minerals > 0) {
            map.put(ResourceType.MINERALS, bd(minerals));
        }
        return Map.copyOf(map);
    }
}