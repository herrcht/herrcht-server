package io.github.herrcht.shared.config;

import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@ConfigurationProperties(prefix = "herrcht.game")
@Getter
@Setter
public class GameProperties {

    private static final Set<Double> ALLOWED_ACCELERATIONS = Set.of(0.5, 1.0, 2.0, 3.0);

    private double acceleration = 1.0;
    private StarterConfig starter = new StarterConfig();
    private EconomyConfig economy = new EconomyConfig();

    @PostConstruct
    public void sanitize() {
        if (!ALLOWED_ACCELERATIONS.contains(acceleration)) {
            log.warn("Invalid herrcht.game.acceleration ({}). Allowed values are {}. Falling back to 1.0.",
                    acceleration, ALLOWED_ACCELERATIONS);
            this.acceleration = 1.0;
        }
        starter.sanitize();
        economy.sanitize();
    }

    @Getter
    @Setter
    public static class StarterConfig {
        public static final BigDecimal MIN_CREDITS = new BigDecimal("100");
        public static final BigDecimal MAX_CREDITS = new BigDecimal("50000");
        public static final BigDecimal MIN_RESOURCE = new BigDecimal("150");
        public static final BigDecimal MAX_RESOURCE = new BigDecimal("50000");
        public static final BigDecimal MIN_POPULATION = new BigDecimal("50");
        public static final BigDecimal MAX_POPULATION = new BigDecimal("5000");

        private BigDecimal credits = new BigDecimal("500");
        private BigDecimal food = new BigDecimal("300");
        private BigDecimal water = new BigDecimal("300");
        private BigDecimal constructionMaterials = new BigDecimal("400");
        private BigDecimal minerals = new BigDecimal("250");
        private BigDecimal population = new BigDecimal("100");

        private List<String> buildings = List.of(
                "ADMINISTRATIVE_CENTER",
                "HOUSING",
                "POWER_PLANT",
                "WATER_TREATMENT_PLANT",
                "HYDROPONIC_FARM",
                "MINING_COMPLEX",
                "MATERIAL_FACTORY"
        );

        public void sanitize() {
            this.credits = clamp(credits, MIN_CREDITS, MAX_CREDITS, new BigDecimal("500"));
            this.food = clamp(food, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("300"));
            this.water = clamp(water, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("300"));
            this.constructionMaterials = clamp(constructionMaterials, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("400"));
            this.minerals = clamp(minerals, MIN_RESOURCE, MAX_RESOURCE, new BigDecimal("250"));
            this.population = clamp(population, MIN_POPULATION, MAX_POPULATION, new BigDecimal("100"));

            Set<String> normalized = new LinkedHashSet<>();
            normalized.add("ADMINISTRATIVE_CENTER");
            if (buildings != null) {
                for (String b : buildings) {
                    if (b != null && !b.isBlank()) {
                        normalized.add(b.trim().toUpperCase());
                    }
                }
            }
            this.buildings = List.copyOf(normalized);
        }

        private static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max, BigDecimal fallback) {
            if (value == null) return fallback;
            if (value.compareTo(min) < 0) return min;
            if (value.compareTo(max) > 0) return max;
            return value;
        }
    }

    @Getter
    @Setter
    public static class EconomyConfig {
        private EconomyRulesConfig rules = new EconomyRulesConfig();
        private Map<String, BuildingConfig> buildings = defaultBuildings();

        public void sanitize() {
            if (rules == null) {
                rules = new EconomyRulesConfig();
            }
            rules.sanitize();

            Map<String, BuildingConfig> defaults = defaultBuildings();
            Map<String, BuildingConfig> normalized = new LinkedHashMap<>();

            if (buildings != null) {
                for (Map.Entry<String, BuildingConfig> entry : buildings.entrySet()) {
                    if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                        String key = entry.getKey().trim().toUpperCase();
                        BuildingConfig cfg = entry.getValue();
                        cfg.sanitize(defaults.get(key));
                        normalized.put(key, cfg);
                    }
                }
            }

            // Garante que todas as construções padrão existam mesmo se removidas parcialmente
            for (Map.Entry<String, BuildingConfig> def : defaults.entrySet()) {
                normalized.putIfAbsent(def.getKey(), def.getValue());
            }
            this.buildings = normalized;
        }

        public static Map<String, BuildingConfig> defaultBuildings() {
            Map<String, BuildingConfig> map = new LinkedHashMap<>();
            map.put("ADMINISTRATIVE_CENTER", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(120), "MINERALS", bd(40)),
                    bd(100), 30, 1.50, 1.40,
                    0, 5,
                    Map.of(), Map.of(),
                    bd(1000), BigDecimal.ZERO, bd(50), bd("0.15")
            ));
            map.put("HOUSING", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(60), "MINERALS", bd(10)),
                    bd(40), 20, 1.42, 1.32,
                    0, 4,
                    Map.of(), Map.of(),
                    BigDecimal.ZERO, bd(250), BigDecimal.ZERO, BigDecimal.ZERO
            ));
            map.put("POWER_PLANT", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(70), "MINERALS", bd(30)),
                    bd(50), 25, 1.45, 1.35,
                    40, 0,
                    Map.of(), Map.of(),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            ));
            map.put("WATER_TREATMENT_PLANT", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(65), "MINERALS", bd(20)),
                    bd(45), 25, 1.45, 1.35,
                    0, 6,
                    Map.of("WATER", bd(60)), Map.of(),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            ));
            map.put("HYDROPONIC_FARM", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(75), "MINERALS", bd(15)),
                    bd(50), 25, 1.45, 1.35,
                    0, 6,
                    Map.of("FOOD", bd(60)), Map.of("WATER", bd(15)),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            ));
            map.put("MINING_COMPLEX", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(80), "MINERALS", bd(25)),
                    bd(60), 30, 1.45, 1.35,
                    0, 8,
                    Map.of("MINERALS", bd(55)), Map.of(),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            ));
            map.put("MATERIAL_FACTORY", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(90), "MINERALS", bd(35)),
                    bd(70), 30, 1.45, 1.35,
                    0, 10,
                    Map.of("CONSTRUCTION_MATERIALS", bd(45)), Map.of("MINERALS", bd(20)),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            ));
            map.put("WAREHOUSE", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(85), "MINERALS", bd(20)),
                    bd(50), 25, 1.48, 1.30,
                    0, 2,
                    Map.of(), Map.of(),
                    bd(1500), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO
            ));
            map.put("MARKET", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(100), "MINERALS", bd(20)),
                    bd(120), 35, 1.48, 1.35,
                    0, 6,
                    Map.of(), Map.of("FOOD", bd(8), "WATER", bd(8)),
                    BigDecimal.ZERO, BigDecimal.ZERO, bd(120), bd("0.25")
            ));
            map.put("INDUSTRY", BuildingConfig.of(
                    Map.of("CONSTRUCTION_MATERIALS", bd(140), "MINERALS", bd(60)),
                    bd(150), 45, 1.50, 1.38,
                    0, 14,
                    Map.of(), Map.of("MINERALS", bd(15)),
                    BigDecimal.ZERO, BigDecimal.ZERO, bd(200), bd("0.45")
            ));
            return map;
        }

        private static BigDecimal bd(int v) {
            return BigDecimal.valueOf(v);
        }

        private static BigDecimal bd(String v) {
            return new BigDecimal(v);
        }
    }

    @Getter
    @Setter
    public static class EconomyRulesConfig {
        private double levelGrowthBase = 1.12;
        private double adminCenterSpeedBonusPerLevel = 0.08;
        private int minBuildDurationSeconds = 3;
        private BigDecimal foodPerCapitaPerHour = new BigDecimal("0.05");
        private BigDecimal waterPerCapitaPerHour = new BigDecimal("0.05");
        private BigDecimal basePopGrowthPerHour = new BigDecimal("0.0082");
        private BigDecimal popStarvationDecayPerHour = new BigDecimal("0.0195");
        private BigDecimal minStorageCapacity = new BigDecimal("500.0000");
        private BigDecimal minPopulation = new BigDecimal("10.0000");
        private double minEnergyEfficiency = 0.25;

        public void sanitize() {
            if (levelGrowthBase < 1.0 || levelGrowthBase > 5.0) {
                levelGrowthBase = 1.12;
            }
            if (adminCenterSpeedBonusPerLevel < 0.0 || adminCenterSpeedBonusPerLevel > 2.0) {
                adminCenterSpeedBonusPerLevel = 0.08;
            }
            if (minBuildDurationSeconds < 1 || minBuildDurationSeconds > 3600) {
                minBuildDurationSeconds = 3;
            }
            foodPerCapitaPerHour = nonNegativeOrDefault(foodPerCapitaPerHour, new BigDecimal("0.05"));
            waterPerCapitaPerHour = nonNegativeOrDefault(waterPerCapitaPerHour, new BigDecimal("0.05"));
            basePopGrowthPerHour = nonNegativeOrDefault(basePopGrowthPerHour, new BigDecimal("0.0082"));
            popStarvationDecayPerHour = nonNegativeOrDefault(popStarvationDecayPerHour, new BigDecimal("0.0195"));
            minStorageCapacity = nonNegativeOrDefault(minStorageCapacity, new BigDecimal("500.0000"));
            minPopulation = nonNegativeOrDefault(minPopulation, new BigDecimal("10.0000"));
            if (minEnergyEfficiency < 0.05 || minEnergyEfficiency > 1.0) {
                minEnergyEfficiency = 0.25;
            }
        }

        private static BigDecimal nonNegativeOrDefault(BigDecimal val, BigDecimal fallback) {
            if (val == null || val.compareTo(BigDecimal.ZERO) < 0) {
                return fallback;
            }
            return val;
        }
    }

    @Getter
    @Setter
    public static class BuildingConfig {
        private Map<String, BigDecimal> baseResourceCosts = new LinkedHashMap<>();
        private BigDecimal baseCreditCost = BigDecimal.ZERO;
        private int baseBuildSeconds = 20;
        private double costMultiplier = 1.45;
        private double timeMultiplier = 1.35;
        private int baseEnergyProduction = 0;
        private int baseEnergyConsumption = 0;
        private Map<String, BigDecimal> baseProductionPerHour = new LinkedHashMap<>();
        private Map<String, BigDecimal> baseConsumptionPerHour = new LinkedHashMap<>();
        private BigDecimal baseStorageBonus = BigDecimal.ZERO;
        private BigDecimal baseHousingBonus = BigDecimal.ZERO;
        private BigDecimal baseJobSlots = BigDecimal.ZERO;
        private BigDecimal creditPerWorkerPerHour = BigDecimal.ZERO;

        public static BuildingConfig of(Map<String, BigDecimal> baseResourceCosts,
                                        BigDecimal baseCreditCost,
                                        int baseBuildSeconds,
                                        double costMultiplier,
                                        double timeMultiplier,
                                        int baseEnergyProduction,
                                        int baseEnergyConsumption,
                                        Map<String, BigDecimal> baseProductionPerHour,
                                        Map<String, BigDecimal> baseConsumptionPerHour,
                                        BigDecimal baseStorageBonus,
                                        BigDecimal baseHousingBonus,
                                        BigDecimal baseJobSlots,
                                        BigDecimal creditPerWorkerPerHour) {
            BuildingConfig c = new BuildingConfig();
            c.baseResourceCosts = new LinkedHashMap<>(baseResourceCosts);
            c.baseCreditCost = baseCreditCost;
            c.baseBuildSeconds = baseBuildSeconds;
            c.costMultiplier = costMultiplier;
            c.timeMultiplier = timeMultiplier;
            c.baseEnergyProduction = baseEnergyProduction;
            c.baseEnergyConsumption = baseEnergyConsumption;
            c.baseProductionPerHour = new LinkedHashMap<>(baseProductionPerHour);
            c.baseConsumptionPerHour = new LinkedHashMap<>(baseConsumptionPerHour);
            c.baseStorageBonus = baseStorageBonus;
            c.baseHousingBonus = baseHousingBonus;
            c.baseJobSlots = baseJobSlots;
            c.creditPerWorkerPerHour = creditPerWorkerPerHour;
            return c;
        }

        public void sanitize(BuildingConfig fallback) {
            this.baseResourceCosts = normalizeResourceMap(baseResourceCosts);
            this.baseCreditCost = nonNegative(baseCreditCost, fallback != null ? fallback.baseCreditCost : BigDecimal.ZERO);
            if (baseBuildSeconds < 1) {
                this.baseBuildSeconds = fallback != null ? fallback.baseBuildSeconds : 20;
            }
            if (costMultiplier < 1.0) {
                this.costMultiplier = fallback != null ? fallback.costMultiplier : 1.45;
            }
            if (timeMultiplier < 1.0) {
                this.timeMultiplier = fallback != null ? fallback.timeMultiplier : 1.35;
            }
            this.baseEnergyProduction = Math.max(0, baseEnergyProduction);
            this.baseEnergyConsumption = Math.max(0, baseEnergyConsumption);
            this.baseProductionPerHour = normalizeResourceMap(baseProductionPerHour);
            this.baseConsumptionPerHour = normalizeResourceMap(baseConsumptionPerHour);
            this.baseStorageBonus = nonNegative(baseStorageBonus, BigDecimal.ZERO);
            this.baseHousingBonus = nonNegative(baseHousingBonus, BigDecimal.ZERO);
            this.baseJobSlots = nonNegative(baseJobSlots, BigDecimal.ZERO);
            this.creditPerWorkerPerHour = nonNegative(creditPerWorkerPerHour, BigDecimal.ZERO);
        }

        private static Map<String, BigDecimal> normalizeResourceMap(Map<String, BigDecimal> raw) {
            if (raw == null || raw.isEmpty()) {
                return Map.of();
            }
            Map<String, BigDecimal> normalized = new LinkedHashMap<>();
            for (Map.Entry<String, BigDecimal> entry : raw.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank()
                        && entry.getValue() != null && entry.getValue().compareTo(BigDecimal.ZERO) > 0) {
                    normalized.put(entry.getKey().trim().toUpperCase(), entry.getValue());
                }
            }
            return Map.copyOf(normalized);
        }

        private static BigDecimal nonNegative(BigDecimal val, BigDecimal fallback) {
            if (val == null || val.compareTo(BigDecimal.ZERO) < 0) {
                return fallback;
            }
            return val;
        }
    }
}