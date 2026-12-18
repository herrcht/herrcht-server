package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.BuildingType;
import io.github.herrcht.apps.game.domain.ResourceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionChainCatalogTest {

    private final BuildingCatalog catalog = new BuildingCatalog();

    @Test
    @DisplayName("All non-power buildings should require energy consumption")
    void allNonPowerBuildingsRequireEnergy() {
        for (Map.Entry<BuildingType, BuildingCatalog.BuildingSpec> entry : catalog.all().entrySet()) {
            BuildingType type = entry.getKey();
            BuildingCatalog.BuildingSpec spec = entry.getValue();
            if (type == BuildingType.POWER_PLANT) {
                assertTrue(spec.baseEnergyProduction().compareTo(BigDecimal.ZERO) > 0, "POWER_PLANT must produce energy");
                assertEquals(0, spec.baseEnergyConsumption().compareTo(BigDecimal.ZERO),
                        "POWER_PLANT should not consume energy");
            } else {
                assertTrue(spec.baseEnergyConsumption().compareTo(BigDecimal.ZERO)  > 0, type + " must consume energy");
            }
        }
    }

    @Test
    @DisplayName("Administrative rules: ADMINISTRATIVE_CENTER provides capacity while other buildings add complexity")
    void administrativeCapacityAndComplexityMatchRules() {
        for (Map.Entry<BuildingType, BuildingCatalog.BuildingSpec> entry : catalog.all().entrySet()) {
            BuildingType type = entry.getKey();
            BuildingCatalog.BuildingSpec spec = entry.getValue();
            if (type == BuildingType.ADMINISTRATIVE_CENTER) {
                assertTrue(spec.baseAdminCapacity().compareTo(BigDecimal.ZERO) > 0,
                        "ADMINISTRATIVE_CENTER must provide admin capacity");
                assertEquals(0, spec.baseAdminComplexity().compareTo(BigDecimal.ZERO),
                        "ADMINISTRATIVE_CENTER should not add admin complexity");
            } else {
                assertEquals(0, spec.baseAdminCapacity().compareTo(BigDecimal.ZERO),
                        type + " should not provide admin capacity");
                assertTrue(spec.baseAdminComplexity().compareTo(BigDecimal.ZERO) > 0,
                        type + " must add admin complexity");
            }
            assertTrue(spec.adminMultiplier() >= 1.0, type + " adminMultiplier must be >= 1.0");
        }
    }

    @Test
    @DisplayName("Layer 1: WATER_TREATMENT_PLANT produces WATER without physical resource inputs")
    void waterTreatmentPlantMatchesChain() {
        BuildingCatalog.BuildingSpec waterPlant = catalog.get(BuildingType.WATER_TREATMENT_PLANT);

        assertEquals(Set.of(ResourceType.WATER), waterPlant.baseProductionPerHour().keySet());
        assertTrue(waterPlant.baseConsumptionPerHour().isEmpty());
    }

    @Test
    @DisplayName("Layer 2: HYDROPONIC_FARM and MINING_COMPLEX consume WATER and produce FOOD/MINERALS")
    void layerTwoBuildingsMatchChain() {
        BuildingCatalog.BuildingSpec farm = catalog.get(BuildingType.HYDROPONIC_FARM);
        assertEquals(Set.of(ResourceType.FOOD), farm.baseProductionPerHour().keySet());
        assertEquals(Set.of(ResourceType.WATER), farm.baseConsumptionPerHour().keySet());

        BuildingCatalog.BuildingSpec mine = catalog.get(BuildingType.MINING_COMPLEX);
        assertEquals(Set.of(ResourceType.MINERALS), mine.baseProductionPerHour().keySet());
        assertEquals(Set.of(ResourceType.WATER), mine.baseConsumptionPerHour().keySet());
    }

    @Test
    @DisplayName("Layer 3: MATERIAL_FACTORY and INDUSTRY match refining and manufacturing chain")
    void layerThreeBuildingsMatchChain() {
        BuildingCatalog.BuildingSpec factory = catalog.get(BuildingType.MATERIAL_FACTORY);
        assertEquals(Set.of(ResourceType.MATERIALS), factory.baseProductionPerHour().keySet());
        assertEquals(
                Set.of(ResourceType.MINERALS, ResourceType.WATER),
                factory.baseConsumptionPerHour().keySet()
        );

        BuildingCatalog.BuildingSpec industry = catalog.get(BuildingType.INDUSTRY);
        assertEquals(Set.of(ResourceType.MANUFACTURED_PRODUCTS), industry.baseProductionPerHour().keySet());
        assertEquals(
                Set.of(ResourceType.MATERIALS, ResourceType.WATER),
                industry.baseConsumptionPerHour().keySet()
        );
    }

    @Test
    @DisplayName("Layer 4: MARKET consumes MANUFACTURED_PRODUCTS, FOOD and WATER while keeping credit rate")
    void marketMatchesChainAndKeepsCreditFormula() {
        BuildingCatalog.BuildingSpec market = catalog.get(BuildingType.MARKET);

        assertTrue(market.baseProductionPerHour().isEmpty());
        assertEquals(
                Set.of(ResourceType.MANUFACTURED_PRODUCTS, ResourceType.FOOD, ResourceType.WATER),
                market.baseConsumptionPerHour().keySet()
        );
        assertEquals(new BigDecimal("2.50"), market.creditPerWorkerPerHour());
    }
}