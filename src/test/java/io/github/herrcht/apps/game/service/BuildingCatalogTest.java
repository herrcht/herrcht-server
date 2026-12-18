package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.BuildingType;
import io.github.herrcht.apps.game.domain.ResourceType;
import io.github.herrcht.apps.shared.config.GameProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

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
        assertEquals(0, BigDecimal.ZERO.compareTo(farm.scaleEnergy(new BigDecimal("10"), 0)));
        assertEquals(0, BigDecimal.ZERO.compareTo(farm.scaleEnergy(BigDecimal.ZERO, 3)));
        assertEquals(BigDecimal.ZERO, farm.scaleAdmin(new BigDecimal("10"), 0));
        assertEquals(BigDecimal.ZERO, farm.scaleAdmin(BigDecimal.ZERO, 3));
    }

    @Test
    @DisplayName("Should scale production, energy, admin, costs and duration accurately")
    void shouldScaleValuesAndUpgradeRequirements() {
        BuildingCatalog.BuildingSpec factory = catalog.get(BuildingType.MATERIAL_FACTORY);

        BigDecimal level1Prod = factory.scaleLinearExp(new BigDecimal("45"), 1);
        BigDecimal level2Prod = factory.scaleLinearExp(new BigDecimal("45"), 2);
        assertEquals(0, new BigDecimal("45").compareTo(level1Prod));
        assertTrue(level2Prod.compareTo(new BigDecimal("100")) > 0);

        // Energia em TW com 4 casas decimais
        BigDecimal level1Energy = factory.scaleEnergy(new BigDecimal("10"), 1);
        BigDecimal level2Energy = factory.scaleEnergy(new BigDecimal("10"), 2);
        assertEquals(new BigDecimal("10.0000"), level1Energy);
        assertTrue(level2Energy.compareTo(new BigDecimal("20.0000")) > 0);

        // Escalonamento administrativo (capacidade e complexidade)
        BuildingCatalog.BuildingSpec adminCenter = catalog.get(BuildingType.ADMINISTRATIVE_CENTER);
        assertEquals(0, new BigDecimal("100").compareTo(adminCenter.scaleAdmin(adminCenter.baseAdminCapacity(), 1)));
        assertTrue(adminCenter.scaleAdmin(adminCenter.baseAdminCapacity(), 2).compareTo(new BigDecimal("200")) > 0);

        Map<ResourceType, BigDecimal> costs = factory.upgradeResourceCosts(1, new BigDecimal("0.10"));
        assertTrue(costs.get(ResourceType.MATERIALS).compareTo(new BigDecimal("90")) > 0);
        assertTrue(costs.get(ResourceType.MINERALS).compareTo(new BigDecimal("35")) > 0);

        BigDecimal creditCost = factory.upgradeCreditCost(1, new BigDecimal("0.10"));
        assertTrue(creditCost.compareTo(new BigDecimal("70")) > 0);

        long normalDuration = factory.upgradeDurationSeconds(1, 1, BigDecimal.ZERO, 1.0);
        long fastDuration = factory.upgradeDurationSeconds(0, 10, BigDecimal.ZERO, 3.0);
        assertTrue(normalDuration > 3L);
        assertTrue(fastDuration >= 3L);
    }

    @Test
    @DisplayName("Should build catalog from custom GameProperties and sanitize invalid weight sums")
    void shouldBuildFromCustomGameProperties() {
        GameProperties props = new GameProperties();
        props.getEconomy().getRules().setLevelGrowthBase(1.25);
        props.getEconomy().getRules().setAdminCenterSpeedBonusPerLevel(0.10);
        props.getEconomy().getRules().setMinBuildDurationSeconds(7);
        props.getEconomy().getRules().setMoraleGrowthDivisor(new BigDecimal("80"));

        // Pesos válidos (soma = 1.0)
        props.getEconomy().getRules().getMoraleWeights().setEnergy(0.20);
        props.getEconomy().getRules().getMoraleWeights().setFood(0.35);
        props.getEconomy().getRules().getMoraleWeights().setWater(0.35);
        props.getEconomy().getRules().getMoraleWeights().setWorkforce(0.10);

        // Soma inválida no productionFactor -> deve restaurar defaults (0.50 / 0.25 / 0.25)
        props.getEconomy().getRules().getProductionFactor().setBase(new BigDecimal("0.80"));
        props.getEconomy().getRules().getProductionFactor().setCorruptionWeight(new BigDecimal("0.40"));
        props.getEconomy().getRules().getProductionFactor().setMoraleWeight(new BigDecimal("0.40"));

        GameProperties.BuildingConfig powerPlant = props.getEconomy().getBuildings().get("POWER_PLANT");
        powerPlant.setBaseEnergyProduction(new BigDecimal("80"));
        powerPlant.setBaseResourceCosts(Map.of(
                "MINERALS", new BigDecimal("50"),
                "UNKNOWN_RESOURCE", new BigDecimal("999")
        ));
        props.sanitize();

        BuildingCatalog customCatalog = new BuildingCatalog(props);

        assertEquals(1.25, customCatalog.getRules().levelGrowthBase());
        assertEquals(0.10, customCatalog.getRules().adminCenterSpeedBonusPerLevel());
        assertEquals(7, customCatalog.getRules().minBuildDurationSeconds());
        assertEquals(new BigDecimal("80"), customCatalog.getRules().moraleGrowthDivisor());

        // Valida pesos da moral customizados
        assertEquals(0.20, customCatalog.getRules().moraleWeights().energy(), 0.0001);
        assertEquals(0.35, customCatalog.getRules().moraleWeights().food(), 0.0001);

        // Valida fallback do productionFactor
        assertEquals(0, new BigDecimal("0.50").compareTo(customCatalog.getRules().productionFactor().base()));
        assertEquals(0, new BigDecimal("0.25").compareTo(customCatalog.getRules().productionFactor().corruptionWeight()));
        assertEquals(0, new BigDecimal("0.25").compareTo(customCatalog.getRules().productionFactor().moraleWeight()));

        BuildingCatalog.BuildingSpec plantSpec = customCatalog.get(BuildingType.POWER_PLANT);
        assertEquals(new BigDecimal("80.0000"), plantSpec.baseEnergyProduction());
        assertEquals(Map.of(ResourceType.MINERALS, new BigDecimal("50")), plantSpec.baseResourceCosts());
        assertEquals(7L, plantSpec.upgradeDurationSeconds(0, 20, BigDecimal.ZERO, 3.0));
    }
}