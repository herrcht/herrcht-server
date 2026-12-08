package io.github.herrcht.planet.service;

import io.github.herrcht.planet.domain.BuildingType;
import io.github.herrcht.planet.domain.ResourceType;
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
}