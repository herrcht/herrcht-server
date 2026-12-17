package io.github.herrcht.game.web.dto;

import io.github.herrcht.game.domain.BuildingType;
import io.github.herrcht.game.domain.ResourceType;
import io.github.herrcht.game.service.BuildingCatalog;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Payload de resposta do endpoint {@code GET /api/economy/coefficients}.
 *
 * <p>Expõe para o front-end as regras globais sanitizadas (incluindo pesos da moral
 * e do fator de produção) e os coeficientes base de todas as construções,
 * permitindo simulações e exibições fiéis no cliente.</p>
 */
public record EconomyCoefficientsResponse(
        RulesDto rules,
        List<BuildingSpecDto> buildings
) {
    /**
     * Pesos da média ponderada da moral planetária (soma garantida = 1.0).
     */
    public record MoraleWeightsDto(
            double energy,
            double food,
            double water,
            double workforce
    ) {
        public static MoraleWeightsDto from(BuildingCatalog.MoraleWeights weights) {
            return new MoraleWeightsDto(
                    weights.energy(),
                    weights.food(),
                    weights.water(),
                    weights.workforce()
            );
        }
    }

    /**
     * Composição do fator global de produção (soma garantida = 1.0).
     */
    public record ProductionFactorDto(
            BigDecimal base,
            BigDecimal corruptionWeight,
            BigDecimal moraleWeight
    ) {
        public static ProductionFactorDto from(BuildingCatalog.ProductionFactorRules rules) {
            return new ProductionFactorDto(
                    rules.base(),
                    rules.corruptionWeight(),
                    rules.moraleWeight()
            );
        }
    }

    /**
     * Regras econômicas globais ativas no servidor.
     */
    public record RulesDto(
            double levelGrowthBase,
            double adminCenterSpeedBonusPerLevel,
            int minBuildDurationSeconds,
            BigDecimal moraleGrowthDivisor,
            MoraleWeightsDto moraleWeights,
            ProductionFactorDto productionFactor
    ) {
        public static RulesDto from(BuildingCatalog.EconomyRules rules) {
            return new RulesDto(
                    rules.levelGrowthBase(),
                    rules.adminCenterSpeedBonusPerLevel(),
                    rules.minBuildDurationSeconds(),
                    rules.moraleGrowthDivisor(),
                    MoraleWeightsDto.from(rules.moraleWeights()),
                    ProductionFactorDto.from(rules.productionFactor())
            );
        }
    }

    /**
     * Coeficientes base (nível 1) e multiplicadores de progressão de uma construção,
     * incluindo capacidade e complexidade administrativa.
     */
    public record BuildingSpecDto(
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
            double adminMultiplier
    ) {
        public static BuildingSpecDto from(BuildingCatalog.BuildingSpec spec) {
            return new BuildingSpecDto(
                    spec.type(),
                    spec.baseResourceCosts(),
                    spec.baseCreditCost(),
                    spec.baseBuildSeconds(),
                    spec.costMultiplier(),
                    spec.timeMultiplier(),
                    spec.baseEnergyProduction(),
                    spec.baseEnergyConsumption(),
                    spec.baseProductionPerHour(),
                    spec.baseConsumptionPerHour(),
                    spec.baseStorageBonus(),
                    spec.baseHousingBonus(),
                    spec.baseJobSlots(),
                    spec.creditPerWorkerPerHour(),
                    spec.baseAdminCapacity(),
                    spec.baseAdminComplexity(),
                    spec.adminMultiplier()
            );
        }
    }

    /**
     * Constrói o DTO completo a partir do {@link BuildingCatalog}.
     */
    public static EconomyCoefficientsResponse from(BuildingCatalog catalog) {
        List<BuildingSpecDto> specs = Arrays.stream(BuildingType.values())
                .map(catalog::get)
                .map(BuildingSpecDto::from)
                .toList();

        return new EconomyCoefficientsResponse(
                RulesDto.from(catalog.getRules()),
                specs
        );
    }
}