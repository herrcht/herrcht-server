package io.github.herrcht.planet.service;

import io.github.herrcht.planet.domain.BuildingType;
import io.github.herrcht.planet.domain.ResourceType;
import io.github.herrcht.shared.config.GameProperties;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BuildingCatalogTest {

    private final BuildingCatalog catalog = new BuildingCatalog();

    @Test
    @DisplayName("Should register all 10 building types")
    void shouldContainAllBuildingTypes() {
        assertEquals(BuildingType.values().length, catalog.all().size());
        for (BuildingType type : BuildingType.values()) {
            assertNotNull(catalog.get(type));
        }
    }

    @Test
    @DisplayName("Should return zero when level <= 0 or base value is zero")
    void shouldReturnZeroForLevelZeroOrZeroBase() {
        BuildingCatalog.BuildingSpec farm = catalog.get(BuildingType.HYDROPONIC_FARM);

        assertEquals(BigDecimal.ZERO, farm.scaleLinearExp(new BigDecimal("60"), 0));
        assertEquals(BigDecimal.ZERO, farm.scaleLinearExp(BigDecimal.ZERO, 3));
        assertEquals(0, farm.scaleEnergy(10, 0));
        assertEquals(0, farm.scaleEnergy(0, 3));
    }

    @Test
    @DisplayName("Should scale production, energy, costs and duration accurately")
    void shouldScaleValuesAndUpgradeRequirements() {
        BuildingCatalog.BuildingSpec factory = catalog.get(BuildingType.MATERIAL_FACTORY);

        BigDecimal level1Prod = factory.scaleLinearExp(new BigDecimal("45"), 1);
        BigDecimal level2Prod = factory.scaleLinearExp(new BigDecimal("45"), 2);
        assertEquals(new BigDecimal("45.0000"), level1Prod);
        assertTrue(level2Prod.compareTo(new BigDecimal("100")) > 0);

        assertEquals(10, factory.scaleEnergy(10, 1));
        assertTrue(factory.scaleEnergy(10, 2) > 20);

        Map<ResourceType, BigDecimal> costs = factory.upgradeResourceCosts(1, new BigDecimal("0.10"));
        assertTrue(costs.get(ResourceType.CONSTRUCTION_MATERIALS).compareTo(new BigDecimal("90")) > 0);
        assertTrue(costs.get(ResourceType.MINERALS).compareTo(new BigDecimal("35")) > 0);

        BigDecimal creditCost = factory.upgradeCreditCost(1, new BigDecimal("0.10"));
        assertTrue(creditCost.compareTo(new BigDecimal("70")) > 0);

        long normalDuration = factory.upgradeDurationSeconds(1, 1, BigDecimal.ZERO, 1.0);
        long fastDuration = factory.upgradeDurationSeconds(0, 10, BigDecimal.ZERO, 3.0);
        assertTrue(normalDuration > 3L);
        assertTrue(fastDuration >= 3L);
    }

    @Test
    @DisplayName("Should build catalog from custom GameProperties and ignore unknown resource keys")
    void shouldBuildFromCustomGameProperties() {
        GameProperties props = new GameProperties();
        props.getEconomy().getRules().setLevelGrowthBase(1.25);
        props.getEconomy().getRules().setAdminCenterSpeedBonusPerLevel(0.10);
        props.getEconomy().getRules().setMinBuildDurationSeconds(7);

        GameProperties.BuildingConfig powerPlant = props.getEconomy().getBuildings().get("POWER_PLANT");
        powerPlant.setBaseEnergyProduction(80);
        powerPlant.setBaseResourceCosts(Map.of(
                "MINERALS", new BigDecimal("50"),
                "UNKNOWN_RESOURCE", new BigDecimal("999")
        ));
        props.sanitize();

        BuildingCatalog customCatalog = new BuildingCatalog(props);

        assertEquals(1.25, customCatalog.getRules().levelGrowthBase());
        assertEquals(0.10, customCatalog.getRules().adminCenterSpeedBonusPerLevel());
        assertEquals(7, customCatalog.getRules().minBuildDurationSeconds());

        BuildingCatalog.BuildingSpec plantSpec = customCatalog.get(BuildingType.POWER_PLANT);
        assertEquals(80, plantSpec.baseEnergyProduction());
        assertEquals(Map.of(ResourceType.MINERALS, new BigDecimal("50")), plantSpec.baseResourceCosts());
        assertEquals(7L, plantSpec.upgradeDurationSeconds(0, 20, BigDecimal.ZERO, 3.0));
    }
}