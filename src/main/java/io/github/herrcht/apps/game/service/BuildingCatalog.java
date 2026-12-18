package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.BuildingType;
import io.github.herrcht.apps.game.domain.ResourceType;
import io.github.herrcht.apps.shared.config.GameProperties;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;

/**
 * Catálogo central das construções e regras econômicas do jogo.
 *
 * <p>Converte as configurações vindas do {@link GameProperties} (YAML/env) em
 * especificações imutáveis, oferecendo métodos auxiliares para cálculo de custos,
 * tempo de obra e escalonamento por nível.</p>
 */
@Component
public class BuildingCatalog {

    private static final MathContext MC = new MathContext(16, RoundingMode.HALF_UP);

    @Getter
    private final EconomyRules rules;
    private final Map<BuildingType, BuildingSpec> specs = new EnumMap<>(BuildingType.class);

    public BuildingCatalog() {
        this(defaultGameProperties());
    }

    @Autowired
    public BuildingCatalog(GameProperties gameProperties) {
        GameProperties.EconomyConfig economy = gameProperties.getEconomy();
        economy.sanitize();

        GameProperties.EconomyRulesConfig r = economy.getRules();
        this.rules = new EconomyRules(
                r.getLevelGrowthBase(),
                r.getAdminCenterSpeedBonusPerLevel(),
                r.getMinBuildDurationSeconds(),
                r.getMoraleGrowthDivisor(),
                new MoraleWeights(
                        r.getMoraleWeights().getEnergy(),
                        r.getMoraleWeights().getFood(),
                        r.getMoraleWeights().getWater(),
                        r.getMoraleWeights().getWorkforce()
                ),
                new ProductionFactorRules(
                        r.getProductionFactor().getBase(),
                        r.getProductionFactor().getCorruptionWeight(),
                        r.getProductionFactor().getMoraleWeight()
                )
        );

        Map<String, GameProperties.BuildingConfig> configured = economy.getBuildings();
        Map<String, GameProperties.BuildingConfig> defaults = GameProperties.EconomyConfig.defaultBuildings();

        for (BuildingType type : BuildingType.values()) {
            GameProperties.BuildingConfig cfg = configured.getOrDefault(type.name(), defaults.get(type.name()));
            specs.put(type, toSpec(type, cfg));
        }
    }

    public BuildingSpec get(BuildingType type) {
        BuildingSpec spec = specs.get(type);
        if (spec == null) {
            throw new IllegalArgumentException("Construção não encontrada no catálogo: " + type);
        }
        return spec;
    }

    /**
     * Retorna uma visão imutável com todas as especificações cadastradas no catálogo.
     */
    public Map<BuildingType, BuildingSpec> all() {
        return Map.copyOf(specs);
    }

    // =========================================================================
    // Records de Regras Globais
    // =========================================================================

    /**
     * Pesos da média ponderada da moral planetária (soma sempre igual a 1.0).
     */
    public record MoraleWeights(
            double energy,
            double food,
            double water,
            double workforce
    ) {}

    /**
     * Composição do fator global de produção (soma sempre igual a 1.0).
     * Exemplo: 50% base + 25% ausência de corrupção + 25% moral.
     */
    public record ProductionFactorRules(
            BigDecimal base,
            BigDecimal corruptionWeight,
            BigDecimal moraleWeight
    ) {}

    /**
     * Regras globais de progressão, tempo de obra, moral e fator de produção.
     */
    public record EconomyRules(
            double levelGrowthBase,
            double adminCenterSpeedBonusPerLevel,
            int minBuildDurationSeconds,
            BigDecimal moraleGrowthDivisor,
            MoraleWeights moraleWeights,
            ProductionFactorRules productionFactor
    ) {}

    // =========================================================================
    // Especificação Individual de cada Construção
    // =========================================================================

    /**
     * Especificação imutável de uma construção no nível 1 e seus multiplicadores.
     */
    public record BuildingSpec(
            BuildingType type,
            Map<ResourceType, BigDecimal> baseResourceCosts,
            BigDecimal baseCreditCost,
            int baseBuildSeconds,
            double costMultiplier,
            double timeMultiplier,
            BigDecimal baseEnergyProduction,
            BigDecimal baseEnergyConsumption,
            Map<ResourceType, BigDecimal> baseProductionPerHour,
            Map<ResourceType, BigDecimal> baseConsumptionPerHour,
            BigDecimal baseStorageBonus,
            BigDecimal baseHousingBonus,
            BigDecimal baseJobSlots,
            BigDecimal creditPerWorkerPerHour,
            BigDecimal baseAdminCapacity,
            BigDecimal baseAdminComplexity,
            double adminMultiplier,
            EconomyRules rules
    ) {
        /**
         * Calcula os custos em recursos físicos para evoluir de {@code currentLevel} para {@code currentLevel + 1}.
         * A corrupção do planeta encarece a obra proporcionalmente.
         */
        public Map<ResourceType, BigDecimal> upgradeResourceCosts(int currentLevel, BigDecimal corruption) {
            BigDecimal multiplier = BigDecimal.valueOf(Math.pow(costMultiplier, currentLevel));
            BigDecimal corruptionPenalty = BigDecimal.ONE.add(nonNegative(corruption), MC);
            Map<ResourceType, BigDecimal> costs = new EnumMap<>(ResourceType.class);

            baseResourceCosts.forEach((res, base) -> {
                BigDecimal value = base.multiply(multiplier, MC)
                        .multiply(corruptionPenalty, MC)
                        .setScale(0, RoundingMode.CEILING);
                costs.put(res, value);
            });
            return costs;
        }

        /**
         * Calcula o custo em créditos para evoluir de {@code currentLevel} para {@code currentLevel + 1}.
         */
        public BigDecimal upgradeCreditCost(int currentLevel, BigDecimal corruption) {
            BigDecimal multiplier = BigDecimal.valueOf(Math.pow(costMultiplier, currentLevel));
            BigDecimal corruptionPenalty = BigDecimal.ONE.add(nonNegative(corruption), MC);
            return baseCreditCost.multiply(multiplier, MC)
                    .multiply(corruptionPenalty, MC)
                    .setScale(0, RoundingMode.CEILING);
        }

        /**
         * Calcula a duração (em segundos) da evolução da obra, considerando:
         * nível atual, bônus de velocidade do Centro Administrativo, corrupção e aceleração do servidor.
         */
        public long upgradeDurationSeconds(int currentLevel,
                                           int adminCenterLevel,
                                           BigDecimal corruption,
                                           double serverAcceleration) {
            double levelFactor = Math.pow(timeMultiplier, currentLevel);
            double adminSpeedBonus = 1.0 + Math.max(0, adminCenterLevel - 1) * rules.adminCenterSpeedBonusPerLevel();
            double corruptionFactor = 1.0 + nonNegative(corruption).doubleValue();
            double accel = serverAcceleration > 0 ? serverAcceleration : 1.0;

            long seconds = Math.round((baseBuildSeconds * levelFactor * corruptionFactor) / (adminSpeedBonus * accel));
            return Math.max(rules.minBuildDurationSeconds(), seconds);
        }

        /**
         * Escalonamento linear-exponencial usado para produção, consumo, estoque, moradia e empregos.
         * Fórmula: {@code base * level * (levelGrowthBase ^ (level - 1))}.
         */
        public BigDecimal scaleLinearExp(BigDecimal base, int level) {
            if (level <= 0 || base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
                return BigDecimal.ZERO;
            }
            BigDecimal growth = BigDecimal.valueOf(Math.pow(rules.levelGrowthBase(), level - 1));
            return base.multiply(BigDecimal.valueOf(level), MC).multiply(growth, MC);
        }

        /**
         * Escalonamento de energia (produção ou consumo) por nível, em TW (4 casas decimais).
         */
        public BigDecimal scaleEnergy(BigDecimal base, int level) {
            if (level <= 0 || base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
                return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            }
            BigDecimal growth = BigDecimal.valueOf(Math.pow(rules.levelGrowthBase(), level - 1));
            return base.multiply(BigDecimal.valueOf(level), MC)
                    .multiply(growth, MC)
                    .setScale(4, RoundingMode.HALF_UP);
        }

        /**
         * Escalonamento da Capacidade ou Complexidade Administrativa por nível.
         * Fórmula: {@code base * level * (adminMultiplier ^ (level - 1))}.
         */
        public BigDecimal scaleAdmin(BigDecimal base, int level) {
            if (level <= 0 || base == null || base.compareTo(BigDecimal.ZERO) <= 0) {
                return BigDecimal.ZERO;
            }
            BigDecimal growth = BigDecimal.valueOf(Math.pow(adminMultiplier, level - 1));
            return base.multiply(BigDecimal.valueOf(level), MC).multiply(growth, MC);
        }

        private static BigDecimal nonNegative(BigDecimal value) {
            if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
                return BigDecimal.ZERO;
            }
            return value;
        }
    }

    // =========================================================================
    // Conversão Auxiliar
    // =========================================================================

    private BuildingSpec toSpec(BuildingType type, GameProperties.BuildingConfig cfg) {
        return new BuildingSpec(
                type,
                toResourceMap(cfg.getBaseResourceCosts()),
                cfg.getBaseCreditCost(),
                cfg.getBaseBuildSeconds(),
                cfg.getCostMultiplier(),
                cfg.getTimeMultiplier(),
                cfg.getBaseEnergyProduction(),
                cfg.getBaseEnergyConsumption(),
                toResourceMap(cfg.getBaseProductionPerHour()),
                toResourceMap(cfg.getBaseConsumptionPerHour()),
                cfg.getBaseStorageBonus(),
                cfg.getBaseHousingBonus(),
                cfg.getBaseJobSlots(),
                cfg.getCreditPerWorkerPerHour(),
                cfg.getBaseAdminCapacity(),
                cfg.getBaseAdminComplexity(),
                cfg.getAdminMultiplier(),
                this.rules
        );
    }

    private static Map<ResourceType, BigDecimal> toResourceMap(Map<String, BigDecimal> raw) {
        if (raw == null || raw.isEmpty()) {
            return Map.of();
        }
        Map<ResourceType, BigDecimal> result = new EnumMap<>(ResourceType.class);
        raw.forEach((key, value) -> {
            if (value != null && value.compareTo(BigDecimal.ZERO) > 0) {
                try {
                    result.put(ResourceType.valueOf(key), value);
                } catch (IllegalArgumentException ignored) {
                    // Ignora chaves de recursos desconhecidas vindas do YAML/configuração
                }
            }
        });
        return Map.copyOf(result);
    }

    private static GameProperties defaultGameProperties() {
        GameProperties props = new GameProperties();
        props.sanitize();
        return props;
    }
}