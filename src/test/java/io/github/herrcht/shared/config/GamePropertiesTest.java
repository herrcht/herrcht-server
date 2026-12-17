package io.github.herrcht.shared.config;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class GamePropertiesTest {

    @ParameterizedTest
    @ValueSource(doubles = {0.5, 1.0, 2.0, 3.0})
    @DisplayName("Should keep valid acceleration values")
    void shouldKeepValidAcceleration(double valid) {
        GameProperties props = new GameProperties();
        props.setAcceleration(valid);
        props.sanitize();
        assertEquals(valid, props.getAcceleration());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, 1.5, 4.0, 10.0})
    @DisplayName("Should fallback to 1.0 when acceleration is not in allowed set")
    void shouldFallbackInvalidAcceleration(double invalid) {
        GameProperties props = new GameProperties();
        props.setAcceleration(invalid);
        props.sanitize();
        assertEquals(1.0, props.getAcceleration());
    }

    @Test
    @DisplayName("Should clamp starter values below min, above max, null, and keep in-range values")
    void shouldClampStarterConfigValues() {
        GameProperties props = new GameProperties();
        GameProperties.StarterConfig starter = props.getStarter();

        starter.setCredits(new BigDecimal("10"));
        starter.setFood(new BigDecimal("5"));
        starter.setWater(BigDecimal.ZERO);
        starter.setConstructionMaterials(new BigDecimal("999999"));
        starter.setMinerals(new BigDecimal("100000"));
        starter.setPopulation(new BigDecimal("350"));

        props.sanitize();

        assertEquals(GameProperties.StarterConfig.MIN_CREDITS, starter.getCredits());
        assertEquals(GameProperties.StarterConfig.MIN_RESOURCE, starter.getFood());
        assertEquals(GameProperties.StarterConfig.MIN_RESOURCE, starter.getWater());
        assertEquals(GameProperties.StarterConfig.MAX_RESOURCE, starter.getConstructionMaterials());
        assertEquals(GameProperties.StarterConfig.MAX_RESOURCE, starter.getMinerals());
        assertEquals(new BigDecimal("350"), starter.getPopulation());
    }

    @Test
    @DisplayName("Should fallback null starter numbers and enforce ADMINISTRATIVE_CENTER in buildings")
    void shouldHandleNullStarterFieldsAndSanitizeBuildings() {
        GameProperties props = new GameProperties();
        GameProperties.StarterConfig starter = props.getStarter();

        starter.setCredits(null);
        starter.setFood(null);
        starter.setWater(null);
        starter.setConstructionMaterials(null);
        starter.setMinerals(null);
        starter.setPopulation(null);
        starter.setBuildings(Arrays.asList(null, "  ", "housing", " POWER_PLANT "));

        props.sanitize();

        assertEquals(new BigDecimal("5000"), starter.getCredits());
        assertEquals(new BigDecimal("300"), starter.getFood());
        assertEquals(new BigDecimal("300"), starter.getWater());
        assertEquals(new BigDecimal("400"), starter.getConstructionMaterials());
        assertEquals(new BigDecimal("250"), starter.getMinerals());
        assertEquals(new BigDecimal("100"), starter.getPopulation());
        assertEquals(List.of("ADMINISTRATIVE_CENTER", "HOUSING", "POWER_PLANT"), starter.getBuildings());
    }

    @Test
    @DisplayName("Should default buildings to ADMINISTRATIVE_CENTER when buildings list is null")
    void shouldHandleNullBuildingsList() {
        GameProperties props = new GameProperties();
        props.getStarter().setBuildings(null);
        props.sanitize();

        assertEquals(List.of("ADMINISTRATIVE_CENTER"), props.getStarter().getBuildings());
    }

    @Test
    @DisplayName("Should sanitize economy rules when out of bounds or null")
    void shouldSanitizeEconomyRules() {
        GameProperties props = new GameProperties();
        GameProperties.EconomyRulesConfig rules = props.getEconomy().getRules();

        rules.setLevelGrowthBase(0.5);
        rules.setAdminCenterSpeedBonusPerLevel(-0.1);
        rules.setMinBuildDurationSeconds(0);
        rules.setFoodPerCapitaPerHour(new BigDecimal("-1"));
        rules.setWaterPerCapitaPerHour(null);
        rules.setBasePopGrowthPerHour(new BigDecimal("-0.01"));
        rules.setPopStarvationDecayPerHour(null);
        rules.setMinStorageCapacity(new BigDecimal("-10"));
        rules.setMinPopulation(null);
        rules.setMinEnergyEfficiency(2.0);

        props.sanitize();

        assertEquals(1.12, rules.getLevelGrowthBase());
        assertEquals(0.08, rules.getAdminCenterSpeedBonusPerLevel());
        assertEquals(3, rules.getMinBuildDurationSeconds());
        assertEquals(new BigDecimal("0.05"), rules.getFoodPerCapitaPerHour());
        assertEquals(new BigDecimal("0.05"), rules.getWaterPerCapitaPerHour());
        assertEquals(new BigDecimal("0.0082"), rules.getBasePopGrowthPerHour());
        assertEquals(new BigDecimal("0.0195"), rules.getPopStarvationDecayPerHour());
        assertEquals(new BigDecimal("500.0000"), rules.getMinStorageCapacity());
        assertEquals(new BigDecimal("10.0000"), rules.getMinPopulation());
        assertEquals(0.25, rules.getMinEnergyEfficiency());

        // Upper bounds check + null rules fallback
        rules.setLevelGrowthBase(6.0);
        rules.setAdminCenterSpeedBonusPerLevel(3.0);
        rules.setMinBuildDurationSeconds(5000);
        rules.setMinEnergyEfficiency(0.01);
        props.sanitize();

        assertEquals(1.12, rules.getLevelGrowthBase());
        assertEquals(0.08, rules.getAdminCenterSpeedBonusPerLevel());
        assertEquals(3, rules.getMinBuildDurationSeconds());
        assertEquals(0.25, rules.getMinEnergyEfficiency());

        props.getEconomy().setRules(null);
        props.sanitize();
        assertNotNull(props.getEconomy().getRules());
    }

    @Test
    @DisplayName("Should sanitize building configurations and restore missing defaults")
    void shouldSanitizeEconomyBuildings() {
        GameProperties props = new GameProperties();

        GameProperties.BuildingConfig invalidWarehouse = new GameProperties.BuildingConfig();
        Map<String, BigDecimal> rawCosts = new HashMap<>();
        rawCosts.put(null, BigDecimal.TEN);
        rawCosts.put("  ", BigDecimal.TEN);
        rawCosts.put("minerals", new BigDecimal("25"));
        rawCosts.put("FOOD", BigDecimal.ZERO);

        invalidWarehouse.setBaseResourceCosts(rawCosts);
        invalidWarehouse.setBaseCreditCost(new BigDecimal("-5"));
        invalidWarehouse.setBaseBuildSeconds(0);
        invalidWarehouse.setCostMultiplier(0.8);
        invalidWarehouse.setTimeMultiplier(0.9);
        invalidWarehouse.setBaseEnergyProduction(new BigDecimal("-10.0"));
        invalidWarehouse.setBaseEnergyConsumption(new BigDecimal("-4"));
        invalidWarehouse.setBaseProductionPerHour(null);
        invalidWarehouse.setBaseConsumptionPerHour(Map.of());
        invalidWarehouse.setBaseStorageBonus(new BigDecimal("-100"));
        invalidWarehouse.setBaseHousingBonus(null);
        invalidWarehouse.setBaseJobSlots(new BigDecimal("-1"));
        invalidWarehouse.setCreditPerWorkerPerHour(null);

        Map<String, GameProperties.BuildingConfig> customMap = new HashMap<>();
        customMap.put(" warehouse ", invalidWarehouse);
        customMap.put("", new GameProperties.BuildingConfig());
        customMap.put("NULL_VAL", null);

        props.getEconomy().setBuildings(customMap);
        props.sanitize();

        Map<String, GameProperties.BuildingConfig> result = props.getEconomy().getBuildings();
        assertEquals(10, result.size());

        GameProperties.BuildingConfig warehouse = result.get("WAREHOUSE");
        assertEquals(Map.of("MINERALS", new BigDecimal("25")), warehouse.getBaseResourceCosts());
        assertEquals(new BigDecimal("50"), warehouse.getBaseCreditCost());
        assertEquals(25, warehouse.getBaseBuildSeconds());
        assertEquals(1.48, warehouse.getCostMultiplier());
        assertEquals(1.30, warehouse.getTimeMultiplier());
        assertEquals(0, warehouse.getBaseEnergyProduction().compareTo(BigDecimal.ZERO));
        assertEquals(0, warehouse.getBaseEnergyConsumption().compareTo(BigDecimal.ZERO));
        assertEquals(BigDecimal.ZERO, warehouse.getBaseStorageBonus());
        assertEquals(BigDecimal.ZERO, warehouse.getBaseHousingBonus());
        assertEquals(BigDecimal.ZERO, warehouse.getBaseJobSlots());
        assertEquals(BigDecimal.ZERO, warehouse.getCreditPerWorkerPerHour());

        // Null buildings map restores all 10 defaults
        props.getEconomy().setBuildings(null);
        props.sanitize();
        assertEquals(10, props.getEconomy().getBuildings().size());
    }
}