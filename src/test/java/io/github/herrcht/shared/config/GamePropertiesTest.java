package io.github.herrcht.shared.config;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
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

        // Abaixo do mínimo
        starter.setCredits(new BigDecimal("10"));
        starter.setFood(new BigDecimal("5"));
        starter.setWater(BigDecimal.ZERO);
        // Acima do máximo
        starter.setConstructionMaterials(new BigDecimal("999999"));
        starter.setMinerals(new BigDecimal("100000"));
        // Dentro da faixa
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

        assertEquals(new BigDecimal("500"), starter.getCredits());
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
}