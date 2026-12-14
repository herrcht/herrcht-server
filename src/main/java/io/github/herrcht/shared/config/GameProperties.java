package io.github.herrcht.shared.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.util.*;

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
            log.warn(
                    "Invalid herrcht.game.acceleration ({}). Allowed values are {}. Falling back to 1.0.",
                    acceleration,
                    ALLOWED_ACCELERATIONS
            );
            this.acceleration = 1.0;
        }
        starter.sanitize();
        economy.sanitize();
    }

    // =========================================================================
    // STARTER CONFIGURATION (Recursos e estruturas iniciais da colônia)
    // =========================================================================

    @Getter
    @Setter
    public static class StarterConfig {

        public static final BigDecimal MIN_CREDITS = new BigDecimal("100");
        public static final BigDecimal MAX_CREDITS = new BigDecimal("50000");
        public static final BigDecimal MIN_RESOURCE = new BigDecimal("150");
        public static final BigDecimal MAX_RESOURCE = new BigDecimal("50000");
        public static final BigDecimal MIN_POPULATION = new BigDecimal("50");
        public static final BigDecimal MAX_POPULATION = new BigDecimal("5000");

        private static final BigDecimal DEFAULT_CREDITS = new BigDecimal("5000");
        private static final BigDecimal DEFAULT_FOOD = new BigDecimal("300");
        private static final BigDecimal DEFAULT_WATER = new BigDecimal("300");
        private static final BigDecimal DEFAULT_CONSTRUCTION_MATERIALS = new BigDecimal("400");
        private static final BigDecimal DEFAULT_MINERALS = new BigDecimal("250");
        private static final BigDecimal DEFAULT_POPULATION = new BigDecimal("100");

        private BigDecimal credits = DEFAULT_CREDITS;
        private BigDecimal food = DEFAULT_FOOD;
        private BigDecimal water = DEFAULT_WATER;
        private BigDecimal constructionMaterials = DEFAULT_CONSTRUCTION_MATERIALS;
        private BigDecimal minerals = DEFAULT_MINERALS;
        private BigDecimal population = DEFAULT_POPULATION;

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
            this.credits = clamp(credits, MIN_CREDITS, MAX_CREDITS, DEFAULT_CREDITS);
            this.food = clamp(food, MIN_RESOURCE, MAX_RESOURCE, DEFAULT_FOOD);
            this.water = clamp(water, MIN_RESOURCE, MAX_RESOURCE, DEFAULT_WATER);
            this.constructionMaterials = clamp(
                    constructionMaterials,
                    MIN_RESOURCE,
                    MAX_RESOURCE,
                    DEFAULT_CONSTRUCTION_MATERIALS
            );
            this.minerals = clamp(minerals, MIN_RESOURCE, MAX_RESOURCE, DEFAULT_MINERALS);
            this.population = clamp(population, MIN_POPULATION, MAX_POPULATION, DEFAULT_POPULATION);

            Set<String> normalized = new LinkedHashSet<>();
            normalized.add("ADMINISTRATIVE_CENTER");
            if (buildings != null) {
                for (String building : buildings) {
                    if (building != null && !building.isBlank()) {
                        normalized.add(building.trim().toUpperCase(Locale.ROOT));
                    }
                }
            }
            this.buildings = List.copyOf(normalized);
        }

        private static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max, BigDecimal fallback) {
            if (value == null) {
                return fallback;
            }
            if (value.compareTo(min) < 0) {
                return min;
            }
            if (value.compareTo(max) > 0) {
                return max;
            }
            return value;
        }
    }

    // =========================================================================
    // ECONOMY CONFIGURATION (Regras globais e catálogo de construções)
    // =========================================================================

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
                        String key = entry.getKey().trim().toUpperCase(Locale.ROOT);
                        BuildingConfig cfg = entry.getValue();
                        cfg.sanitize(defaults.get(key));
                        normalized.put(key, cfg);
                    }
                }
            }

            // Garante que todas as construções padrão existam mesmo se removidas parcialmente no YAML
            for (Map.Entry<String, BuildingConfig> def : defaults.entrySet()) {
                normalized.putIfAbsent(def.getKey(), def.getValue());
            }
            this.buildings = normalized;
        }

        public static Map<String, BuildingConfig> defaultBuildings() {
            Map<String, BuildingConfig> map = new LinkedHashMap<>();

            map.put("ADMINISTRATIVE_CENTER", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(120), "MINERALS", bd(40)))
                    .creditCost(bd(100))
                    .buildSeconds(30)
                    .costMultiplier(1.50)
                    .timeMultiplier(1.40)
                    .energyConsumption(5)
                    .storageBonus(bd(1000))
                    .jobSlots(bd(50))
                    .creditPerWorkerPerHour(bd("1.50"))
                    .build());

            map.put("HOUSING", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(60), "MINERALS", bd(10)))
                    .creditCost(bd(40))
                    .buildSeconds(20)
                    .costMultiplier(1.42)
                    .timeMultiplier(1.32)
                    .energyConsumption(4)
                    .housingBonus(bd(250))
                    .build());

            map.put("POWER_PLANT", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(70), "MINERALS", bd(30)))
                    .creditCost(bd(50))
                    .buildSeconds(25)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyProduction(40)
                    .build());

            map.put("WATER_TREATMENT_PLANT", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(65), "MINERALS", bd(20)))
                    .creditCost(bd(45))
                    .buildSeconds(25)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(6)
                    .productionPerHour(Map.of("WATER", bd(60)))
                    .build());

            map.put("HYDROPONIC_FARM", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(75), "MINERALS", bd(15)))
                    .creditCost(bd(50))
                    .buildSeconds(25)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(6)
                    .productionPerHour(Map.of("FOOD", bd(60)))
                    .consumptionPerHour(Map.of("WATER", bd(15)))
                    .build());

            map.put("MINING_COMPLEX", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(80), "MINERALS", bd(25)))
                    .creditCost(bd(60))
                    .buildSeconds(30)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(8)
                    .productionPerHour(Map.of("MINERALS", bd(55)))
                    .build());

            map.put("MATERIAL_FACTORY", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(90), "MINERALS", bd(35)))
                    .creditCost(bd(70))
                    .buildSeconds(30)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(10)
                    .productionPerHour(Map.of("CONSTRUCTION_MATERIALS", bd(45)))
                    .consumptionPerHour(Map.of("MINERALS", bd(20)))
                    .build());

            map.put("WAREHOUSE", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(85), "MINERALS", bd(20)))
                    .creditCost(bd(50))
                    .buildSeconds(25)
                    .costMultiplier(1.48)
                    .timeMultiplier(1.30)
                    .energyConsumption(2)
                    .storageBonus(bd(1500))
                    .build());

            map.put("MARKET", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(100), "MINERALS", bd(20)))
                    .creditCost(bd(120))
                    .buildSeconds(35)
                    .costMultiplier(1.48)
                    .timeMultiplier(1.35)
                    .energyConsumption(6)
                    .consumptionPerHour(Map.of("FOOD", bd(8), "WATER", bd(8)))
                    .jobSlots(bd(120))
                    .creditPerWorkerPerHour(bd("2.50"))
                    .build());

            map.put("INDUSTRY", BuildingConfig.builder()
                    .resourceCosts(Map.of("CONSTRUCTION_MATERIALS", bd(140), "MINERALS", bd(60)))
                    .creditCost(bd(150))
                    .buildSeconds(45)
                    .costMultiplier(1.50)
                    .timeMultiplier(1.38)
                    .energyConsumption(14)
                    .consumptionPerHour(Map.of("MINERALS", bd(15)))
                    .jobSlots(bd(200))
                    .creditPerWorkerPerHour(bd("4.50"))
                    .build());

            return map;
        }

        private static BigDecimal bd(int value) {
            return BigDecimal.valueOf(value);
        }

        private static BigDecimal bd(String value) {
            return new BigDecimal(value);
        }
    }

    // =========================================================================
    // ECONOMY RULES (Curvas demográficas, eficiência e limites globais)
    // =========================================================================

    @Getter
    @Setter
    public static class EconomyRulesConfig {

        private static final BigDecimal DEFAULT_FOOD_PER_CAPITA = new BigDecimal("0.05");
        private static final BigDecimal DEFAULT_WATER_PER_CAPITA = new BigDecimal("0.05");
        private static final BigDecimal DEFAULT_POP_GROWTH = new BigDecimal("0.0082");
        private static final BigDecimal DEFAULT_POP_STARVATION_DECAY = new BigDecimal("0.0195");
        private static final BigDecimal DEFAULT_MIN_STORAGE = new BigDecimal("500.0000");
        private static final BigDecimal DEFAULT_MIN_POPULATION = new BigDecimal("10.0000");

        private double levelGrowthBase = 1.12;
        private double adminCenterSpeedBonusPerLevel = 0.08;
        private int minBuildDurationSeconds = 3;

        private BigDecimal foodPerCapitaPerHour = DEFAULT_FOOD_PER_CAPITA;
        private BigDecimal waterPerCapitaPerHour = DEFAULT_WATER_PER_CAPITA;
        private BigDecimal basePopGrowthPerHour = DEFAULT_POP_GROWTH;
        private BigDecimal popStarvationDecayPerHour = DEFAULT_POP_STARVATION_DECAY;

        private BigDecimal minStorageCapacity = DEFAULT_MIN_STORAGE;
        private BigDecimal minPopulation = DEFAULT_MIN_POPULATION;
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

            foodPerCapitaPerHour = nonNegativeOrDefault(foodPerCapitaPerHour, DEFAULT_FOOD_PER_CAPITA);
            waterPerCapitaPerHour = nonNegativeOrDefault(waterPerCapitaPerHour, DEFAULT_WATER_PER_CAPITA);
            basePopGrowthPerHour = nonNegativeOrDefault(basePopGrowthPerHour, DEFAULT_POP_GROWTH);
            popStarvationDecayPerHour = nonNegativeOrDefault(popStarvationDecayPerHour, DEFAULT_POP_STARVATION_DECAY);

            minStorageCapacity = nonNegativeOrDefault(minStorageCapacity, DEFAULT_MIN_STORAGE);
            minPopulation = nonNegativeOrDefault(minPopulation, DEFAULT_MIN_POPULATION);

            if (minEnergyEfficiency < 0.05 || minEnergyEfficiency > 1.0) {
                minEnergyEfficiency = 0.25;
            }
        }

        private static BigDecimal nonNegativeOrDefault(BigDecimal value, BigDecimal fallback) {
            if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
                return fallback;
            }
            return value;
        }
    }

    // =========================================================================
    // BUILDING CONFIGURATION (Especificação individual de cada edifício)
    // =========================================================================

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

        public static Builder builder() {
            return new Builder();
        }

        public void sanitize(BuildingConfig fallback) {
            this.baseResourceCosts = normalizeResourceMap(baseResourceCosts);
            this.baseCreditCost = nonNegative(
                    baseCreditCost,
                    fallback != null ? fallback.baseCreditCost : BigDecimal.ZERO
            );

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
                if (entry.getKey() != null
                        && !entry.getKey().isBlank()
                        && entry.getValue() != null
                        && entry.getValue().compareTo(BigDecimal.ZERO) > 0) {
                    normalized.put(entry.getKey().trim().toUpperCase(Locale.ROOT), entry.getValue());
                }
            }
            return Map.copyOf(normalized);
        }

        private static BigDecimal nonNegative(BigDecimal value, BigDecimal fallback) {
            if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
                return fallback;
            }
            return value;
        }

        public static final class Builder {
            private final BuildingConfig config = new BuildingConfig();

            public Builder resourceCosts(Map<String, BigDecimal> costs) {
                config.baseResourceCosts = new LinkedHashMap<>(costs);
                return this;
            }

            public Builder creditCost(BigDecimal creditCost) {
                config.baseCreditCost = creditCost;
                return this;
            }

            public Builder buildSeconds(int buildSeconds) {
                config.baseBuildSeconds = buildSeconds;
                return this;
            }

            public Builder costMultiplier(double costMultiplier) {
                config.costMultiplier = costMultiplier;
                return this;
            }

            public Builder timeMultiplier(double timeMultiplier) {
                config.timeMultiplier = timeMultiplier;
                return this;
            }

            public Builder energyProduction(int energyProduction) {
                config.baseEnergyProduction = energyProduction;
                return this;
            }

            public Builder energyConsumption(int energyConsumption) {
                config.baseEnergyConsumption = energyConsumption;
                return this;
            }

            public Builder productionPerHour(Map<String, BigDecimal> productionPerHour) {
                config.baseProductionPerHour = new LinkedHashMap<>(productionPerHour);
                return this;
            }

            public Builder consumptionPerHour(Map<String, BigDecimal> consumptionPerHour) {
                config.baseConsumptionPerHour = new LinkedHashMap<>(consumptionPerHour);
                return this;
            }

            public Builder storageBonus(BigDecimal storageBonus) {
                config.baseStorageBonus = storageBonus;
                return this;
            }

            public Builder housingBonus(BigDecimal housingBonus) {
                config.baseHousingBonus = housingBonus;
                return this;
            }

            public Builder jobSlots(BigDecimal jobSlots) {
                config.baseJobSlots = jobSlots;
                return this;
            }

            public Builder creditPerWorkerPerHour(BigDecimal creditPerWorkerPerHour) {
                config.creditPerWorkerPerHour = creditPerWorkerPerHour;
                return this;
            }

            public BuildingConfig build() {
                return config;
            }
        }
    }
}