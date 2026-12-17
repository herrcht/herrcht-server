package io.github.herrcht.shared.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import java.math.RoundingMode;
import java.math.BigDecimal;
import java.util.*;

/**
 * Propriedades globais do jogo carregadas via {@code application.yml} / variáveis de ambiente.
 *
 * <p>Todos os valores passam por {@link #sanitize()} na inicialização para garantir limites seguros
 * (evitando divisão por zero, somas de pesos inválidas ou valores negativos acidentais).</p>
 */
@Slf4j
@Configuration
@ConfigurationProperties(prefix = "herrcht.game")
@Getter
@Setter
public class GameProperties {

    private static final Set<Double> ALLOWED_ACCELERATIONS = Set.of(0.5, 1.0, 2.0, 3.0);

    /**
     * Multiplicador global de velocidade do servidor (ex.: 1.0x normal, 2.0x acelerado).
     */
    private double acceleration = 1.0;

    /**
     * Pacote inicial de recursos, créditos, população e construções de uma nova colônia.
     */
    private StarterConfig starter = new StarterConfig();

    /**
     * Regras econômicas globais e catálogo padrão de construções.
     */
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
    // 1. STARTER CONFIGURATION (Recursos e estruturas iniciais da colônia)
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
        private static final BigDecimal DEFAULT_MATERIALS = new BigDecimal("400");
        private static final BigDecimal DEFAULT_MINERALS = new BigDecimal("250");
        private static final BigDecimal DEFAULT_POPULATION = new BigDecimal("100");

        private BigDecimal credits = DEFAULT_CREDITS;
        private BigDecimal food = DEFAULT_FOOD;
        private BigDecimal water = DEFAULT_WATER;
        private BigDecimal constructionMaterials = DEFAULT_MATERIALS;
        private BigDecimal minerals = DEFAULT_MINERALS;
        private BigDecimal population = DEFAULT_POPULATION;

        /**
         * Construções que já iniciam no nível 1 na fundação da capital.
         */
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
                    constructionMaterials, MIN_RESOURCE, MAX_RESOURCE, DEFAULT_MATERIALS
            );
            this.minerals = clamp(minerals, MIN_RESOURCE, MAX_RESOURCE, DEFAULT_MINERALS);
            this.population = clamp(population, MIN_POPULATION, MAX_POPULATION, DEFAULT_POPULATION);

            Set<String> normalized = new LinkedHashSet<>();
            // O Centro Administrativo é sempre obrigatório na fundação da colônia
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
            if (value == null) return fallback;
            if (value.compareTo(min) < 0) return min;
            if (value.compareTo(max) > 0) return max;
            return value;
        }
    }

    // =========================================================================
    // 2. ECONOMY CONFIGURATION (Regras globais e catálogo de construções)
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

            // Garante que todas as construções padrão existam mesmo se omitidas parcialmente no YAML
            for (Map.Entry<String, BuildingConfig> def : defaults.entrySet()) {
                normalized.putIfAbsent(def.getKey(), def.getValue());
            }
            this.buildings = normalized;
        }

        /**
         * Catálogo padrão de construções (nível 1), incluindo os coeficientes
         * de Capacidade e Complexidade Administrativa.
         */
        public static Map<String, BuildingConfig> defaultBuildings() {
            Map<String, BuildingConfig> map = new LinkedHashMap<>();

            map.put("ADMINISTRATIVE_CENTER", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(120), "MINERALS", bd(40)))
                    .creditCost(bd(100))
                    .buildSeconds(30)
                    .costMultiplier(1.50)
                    .timeMultiplier(1.40)
                    .energyConsumption(5)
                    .storageBonus(bd(1000))
                    .jobSlots(bd(50))
                    .creditPerWorkerPerHour(bd("1.50"))
                    .adminCapacity(bd(100))
                    .adminComplexity(bd(0))
                    .adminMultiplier(1.25)
                    .build());

            map.put("HOUSING", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(60), "MINERALS", bd(10)))
                    .creditCost(bd(40))
                    .buildSeconds(20)
                    .costMultiplier(1.42)
                    .timeMultiplier(1.32)
                    .energyConsumption(4)
                    .housingBonus(bd(250))
                    .adminComplexity(bd(5))
                    .adminMultiplier(1.10)
                    .build());

            map.put("POWER_PLANT", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(70), "MINERALS", bd(30)))
                    .creditCost(bd(50))
                    .buildSeconds(25)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyProduction(40)
                    .adminComplexity(bd(8))
                    .adminMultiplier(1.12)
                    .build());

            map.put("WATER_TREATMENT_PLANT", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(65), "MINERALS", bd(20)))
                    .creditCost(bd(45))
                    .buildSeconds(25)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(6)
                    .productionPerHour(Map.of("WATER", bd(60)))
                    .adminComplexity(bd(8))
                    .adminMultiplier(1.12)
                    .build());

            map.put("HYDROPONIC_FARM", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(75), "MINERALS", bd(15)))
                    .creditCost(bd(50))
                    .buildSeconds(25)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(6)
                    .productionPerHour(Map.of("FOOD", bd(60)))
                    .consumptionPerHour(Map.of("WATER", bd(15)))
                    .adminComplexity(bd(8))
                    .adminMultiplier(1.12)
                    .build());

            map.put("MINING_COMPLEX", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(80), "MINERALS", bd(25)))
                    .creditCost(bd(60))
                    .buildSeconds(30)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(8)
                    .productionPerHour(Map.of("MINERALS", bd(55)))
                    .consumptionPerHour(Map.of("WATER", bd(10)))
                    .adminComplexity(bd(10))
                    .adminMultiplier(1.15)
                    .build());

            map.put("MATERIAL_FACTORY", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(90), "MINERALS", bd(35)))
                    .creditCost(bd(70))
                    .buildSeconds(30)
                    .costMultiplier(1.45)
                    .timeMultiplier(1.35)
                    .energyConsumption(10)
                    .productionPerHour(Map.of("MATERIALS", bd(45)))
                    .consumptionPerHour(Map.of("MINERALS", bd(20), "WATER", bd(10)))
                    .adminComplexity(bd(12))
                    .adminMultiplier(1.15)
                    .build());

            map.put("WAREHOUSE", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(85), "MINERALS", bd(20)))
                    .creditCost(bd(50))
                    .buildSeconds(25)
                    .costMultiplier(1.48)
                    .timeMultiplier(1.30)
                    .energyConsumption(2)
                    .storageBonus(bd(1500))
                    .adminComplexity(bd(4))
                    .adminMultiplier(1.08)
                    .build());

            map.put("MARKET", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(100), "MINERALS", bd(20)))
                    .creditCost(bd(120))
                    .buildSeconds(35)
                    .costMultiplier(1.48)
                    .timeMultiplier(1.35)
                    .energyConsumption(6)
                    .consumptionPerHour(Map.of(
                            "MANUFACTURED_PRODUCTS", bd(8),
                            "FOOD", bd(8),
                            "WATER", bd(8)
                    ))
                    .jobSlots(bd(120))
                    .creditPerWorkerPerHour(bd("2.50"))
                    .adminComplexity(bd(15))
                    .adminMultiplier(1.18)
                    .build());

            map.put("INDUSTRY", BuildingConfig.builder()
                    .resourceCosts(Map.of("MATERIALS", bd(140), "MINERALS", bd(60)))
                    .creditCost(bd(150))
                    .buildSeconds(45)
                    .costMultiplier(1.50)
                    .timeMultiplier(1.38)
                    .energyConsumption(14)
                    .productionPerHour(Map.of("MANUFACTURED_PRODUCTS", bd(30)))
                    .consumptionPerHour(Map.of("MATERIALS", bd(15), "WATER", bd(12)))
                    .jobSlots(bd(200))
                    .creditPerWorkerPerHour(bd("4.50"))
                    .adminComplexity(bd(20))
                    .adminMultiplier(1.20)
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
    // 3. ECONOMY RULES (Curvas demográficas, moral, produção e limites)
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
        private static final BigDecimal DEFAULT_MORALE_GROWTH_DIVISOR = new BigDecimal("75");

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

        /**
         * Divisor da moral no crescimento populacional.
         * Ex.: moral 75 / 75 = multiplicador 1.0x (neutro); moral 100 / 75 = 1.33x.
         */
        private BigDecimal moraleGrowthDivisor = DEFAULT_MORALE_GROWTH_DIVISOR;

        /**
         * Pesos da média ponderada da moral planetária (soma sempre igual a 1.0).
         */
        private MoraleWeightsConfig moraleWeights = new MoraleWeightsConfig();

        /**
         * Fragmentação do fator global de produção (soma sempre igual a 1.0).
         */
        private ProductionFactorConfig productionFactor = new ProductionFactorConfig();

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

            if (moraleGrowthDivisor == null
                    || moraleGrowthDivisor.compareTo(new BigDecimal("10")) < 0
                    || moraleGrowthDivisor.compareTo(new BigDecimal("500")) > 0) {
                moraleGrowthDivisor = DEFAULT_MORALE_GROWTH_DIVISOR;
            }

            if (moraleWeights == null) {
                moraleWeights = new MoraleWeightsConfig();
            }
            moraleWeights.sanitize();

            if (productionFactor == null) {
                productionFactor = new ProductionFactorConfig();
            }
            productionFactor.sanitize();
        }

        private static BigDecimal nonNegativeOrDefault(BigDecimal value, BigDecimal fallback) {
            if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
                return fallback;
            }
            return value;
        }
    }

    // =========================================================================
    // 4. MORALE WEIGHTS (Soma obrigatória = 1.0 com limites min/max por item)
    // =========================================================================

    @Getter
    @Setter
    public static class MoraleWeightsConfig {

        private static final double MIN_WEIGHT = 0.05;
        private static final double MAX_WEIGHT = 0.60;
        private static final double EPSILON = 0.0001;

        private static final double DEFAULT_ENERGY = 0.25;
        private static final double DEFAULT_FOOD = 0.30;
        private static final double DEFAULT_WATER = 0.30;
        private static final double DEFAULT_WORKFORCE = 0.15;

        private double energy = DEFAULT_ENERGY;
        private double food = DEFAULT_FOOD;
        private double water = DEFAULT_WATER;
        private double workforce = DEFAULT_WORKFORCE;

        /**
         * Aplica teto mínimo/máximo em cada peso e garante que a soma seja exatamente 1.0.
         * Caso contrário, restaura os pesos padrão.
         */
        public void sanitize() {
            double e = clampDouble(energy, MIN_WEIGHT, MAX_WEIGHT, DEFAULT_ENERGY);
            double f = clampDouble(food, MIN_WEIGHT, MAX_WEIGHT, DEFAULT_FOOD);
            double w = clampDouble(water, MIN_WEIGHT, MAX_WEIGHT, DEFAULT_WATER);
            double wf = clampDouble(workforce, MIN_WEIGHT, MAX_WEIGHT, DEFAULT_WORKFORCE);

            double sum = e + f + w + wf;
            if (Math.abs(sum - 1.0) > EPSILON) {
                log.warn("Invalid herrcht.game.economy.rules.morale-weights sum ({}). Falling back to defaults.", sum);
                this.energy = DEFAULT_ENERGY;
                this.food = DEFAULT_FOOD;
                this.water = DEFAULT_WATER;
                this.workforce = DEFAULT_WORKFORCE;
                return;
            }

            this.energy = e;
            this.food = f;
            this.water = w;
            this.workforce = wf;
        }

        private static double clampDouble(double value, double min, double max, double fallback) {
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return fallback;
            }
            return Math.max(min, Math.min(max, value));
        }
    }

    // =========================================================================
    // 5. PRODUCTION FACTOR WEIGHTS (Soma obrigatória = 1.0 com limites min/max)
    // =========================================================================

    @Getter
    @Setter
    public static class ProductionFactorConfig {

        private static final BigDecimal MIN_BASE = new BigDecimal("0.20");
        private static final BigDecimal MAX_BASE = new BigDecimal("0.80");
        private static final BigDecimal MIN_MODIFIER = new BigDecimal("0.10");
        private static final BigDecimal MAX_MODIFIER = new BigDecimal("0.50");
        private static final BigDecimal EPSILON = new BigDecimal("0.0001");

        private static final BigDecimal DEFAULT_BASE = new BigDecimal("0.50");
        private static final BigDecimal DEFAULT_CORRUPTION_WEIGHT = new BigDecimal("0.25");
        private static final BigDecimal DEFAULT_MORALE_WEIGHT = new BigDecimal("0.25");

        private BigDecimal base = DEFAULT_BASE;
        private BigDecimal corruptionWeight = DEFAULT_CORRUPTION_WEIGHT;
        private BigDecimal moraleWeight = DEFAULT_MORALE_WEIGHT;

        /**
         * Aplica teto mínimo/máximo em cada componente e garante que a soma seja exatamente 1.0.
         * Caso contrário, restaura os valores padrão.
         */
        public void sanitize() {
            BigDecimal b = clampBd(base, MIN_BASE, MAX_BASE, DEFAULT_BASE);
            BigDecimal c = clampBd(corruptionWeight, MIN_MODIFIER, MAX_MODIFIER, DEFAULT_CORRUPTION_WEIGHT);
            BigDecimal m = clampBd(moraleWeight, MIN_MODIFIER, MAX_MODIFIER, DEFAULT_MORALE_WEIGHT);

            BigDecimal sum = b.add(c).add(m);
            if (sum.subtract(BigDecimal.ONE).abs().compareTo(EPSILON) > 0) {
                log.warn("Invalid herrcht.game.economy.rules.production-factor sum ({}). Falling back to defaults.", sum);
                this.base = DEFAULT_BASE;
                this.corruptionWeight = DEFAULT_CORRUPTION_WEIGHT;
                this.moraleWeight = DEFAULT_MORALE_WEIGHT;
                return;
            }

            this.base = b;
            this.corruptionWeight = c;
            this.moraleWeight = m;
        }

        private static BigDecimal clampBd(BigDecimal value, BigDecimal min, BigDecimal max, BigDecimal fallback) {
            if (value == null) return fallback;
            if (value.compareTo(min) < 0) return min;
            if (value.compareTo(max) > 0) return max;
            return value;
        }
    }

    // =========================================================================
    // 6. BUILDING CONFIGURATION (Especificação individual de cada edifício)
    // =========================================================================

    @Getter
    @Setter
    public static class BuildingConfig {

        private Map<String, BigDecimal> baseResourceCosts = new LinkedHashMap<>();
        private BigDecimal baseCreditCost = BigDecimal.ZERO;
        private int baseBuildSeconds = 20;
        private double costMultiplier = 1.45;
        private double timeMultiplier = 1.35;

        private BigDecimal baseEnergyProduction = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal baseEnergyConsumption = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        private Map<String, BigDecimal> baseProductionPerHour = new LinkedHashMap<>();
        private Map<String, BigDecimal> baseConsumptionPerHour = new LinkedHashMap<>();

        private BigDecimal baseStorageBonus = BigDecimal.ZERO;
        private BigDecimal baseHousingBonus = BigDecimal.ZERO;
        private BigDecimal baseJobSlots = BigDecimal.ZERO;
        private BigDecimal creditPerWorkerPerHour = BigDecimal.ZERO;

        /** Capacidade administrativa concedida no nível 1 (ex.: ADMINISTRATIVE_CENTER). */
        private BigDecimal baseAdminCapacity = BigDecimal.ZERO;

        /** Complexidade administrativa gerada no nível 1 (demais construções). */
        private BigDecimal baseAdminComplexity = BigDecimal.ZERO;

        /** Multiplicador exponencial de crescimento da capacidade/complexidade por nível. */
        private double adminMultiplier = 1.15;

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

            this.baseEnergyProduction = nonNegative(baseEnergyProduction, BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);
            this.baseEnergyConsumption = nonNegative(baseEnergyConsumption, BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);

            this.baseProductionPerHour = normalizeResourceMap(baseProductionPerHour);
            this.baseConsumptionPerHour = normalizeResourceMap(baseConsumptionPerHour);

            this.baseStorageBonus = nonNegative(baseStorageBonus, BigDecimal.ZERO);
            this.baseHousingBonus = nonNegative(baseHousingBonus, BigDecimal.ZERO);
            this.baseJobSlots = nonNegative(baseJobSlots, BigDecimal.ZERO);
            this.creditPerWorkerPerHour = nonNegative(creditPerWorkerPerHour, BigDecimal.ZERO);

            this.baseAdminCapacity = nonNegative(baseAdminCapacity, BigDecimal.ZERO);
            this.baseAdminComplexity = nonNegative(baseAdminComplexity, BigDecimal.ZERO);
            if (adminMultiplier < 1.0) {
                this.adminMultiplier = fallback != null ? fallback.adminMultiplier : 1.15;
            }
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
                config.baseEnergyProduction = BigDecimal.valueOf(energyProduction)
                        .setScale(4, RoundingMode.HALF_UP);
                return this;
            }

            public Builder energyProduction(BigDecimal energyProduction) {
                config.baseEnergyProduction = energyProduction != null
                        ? energyProduction.setScale(4, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
                return this;
            }

            public Builder energyConsumption(int energyConsumption) {
                config.baseEnergyConsumption = BigDecimal.valueOf(energyConsumption)
                        .setScale(4, RoundingMode.HALF_UP);
                return this;
            }

            public Builder energyConsumption(BigDecimal energyConsumption) {
                config.baseEnergyConsumption = energyConsumption != null
                        ? energyConsumption.setScale(4, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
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

            public Builder adminCapacity(BigDecimal adminCapacity) {
                config.baseAdminCapacity = adminCapacity;
                return this;
            }

            public Builder adminComplexity(BigDecimal adminComplexity) {
                config.baseAdminComplexity = adminComplexity;
                return this;
            }

            public Builder adminMultiplier(double adminMultiplier) {
                config.adminMultiplier = adminMultiplier;
                return this;
            }

            public BuildingConfig build() {
                return config;
            }
        }
    }
}