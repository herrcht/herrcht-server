package io.github.herrcht.planet.web.dto;

import io.github.herrcht.planet.domain.BuildingType;
import io.github.herrcht.planet.domain.ResourceType;
import io.github.herrcht.planet.service.BuildingCatalog;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public record EconomyCoefficientsResponse(
        RulesDto rules,
        List<BuildingSpecDto> buildings
) {
    public record RulesDto(
            double levelGrowthBase,
            double adminCenterSpeedBonusPerLevel,
            int minBuildDurationSeconds
    ) {
        public static RulesDto from(BuildingCatalog.EconomyRules rules) {
            return new RulesDto(
                    rules.levelGrowthBase(),
                    rules.adminCenterSpeedBonusPerLevel(),
                    rules.minBuildDurationSeconds()
            );
        }
    }

    public record BuildingSpecDto(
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
                    spec.creditPerWorkerPerHour()
            );
        }
    }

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