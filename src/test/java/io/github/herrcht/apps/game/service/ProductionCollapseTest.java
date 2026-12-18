package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.BuildingType;
import io.github.herrcht.apps.game.domain.Planet;
import io.github.herrcht.apps.game.domain.ResourceType;
import io.github.herrcht.apps.game.repository.PlanetBuildingRepository;
import io.github.herrcht.apps.game.repository.PlanetResourceRepository;
import io.github.herrcht.apps.game.repository.ScheduledEventRepository;
import io.github.herrcht.apps.shared.config.GameProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class ProductionCollapseTest {

    @Mock
    private PlanetResourceRepository resourceRepository;

    @Mock
    private PlanetBuildingRepository buildingRepository;

    @Mock
    private ScheduledEventRepository eventRepository;

    private PlanetEconomyService economyService;
    private Planet planet;

    @BeforeEach
    void setUp() {
        GameProperties gameProperties = new GameProperties();
        gameProperties.setAcceleration(1.0);
        BuildingCatalog catalog = new BuildingCatalog();
        economyService = new PlanetEconomyService(
                gameProperties, catalog, resourceRepository, buildingRepository, eventRepository
        );

        planet = new Planet(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Colônia Teste",
                new BigDecimal("100.0000"),
                Instant.parse("2026-12-17T12:00:00Z")
        );
        // Moral 100 e corrupção 0 => productionFactor = 1.00 (isola o teste nos fatores de energia e insumo)
        planet.setMorale(new BigDecimal("100.00"));
        planet.setCorruption(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("Sem POWER_PLANT (energia produzida = 0), eficiência energética e produção da cadeia devem ser 0")
    void shouldHaltAllProductionWhenEnergyIsZero() {
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        levels.put(BuildingType.WATER_TREATMENT_PLANT, 1);
        levels.put(BuildingType.HYDROPONIC_FARM, 1);
        levels.put(BuildingType.MINING_COMPLEX, 1);
        levels.put(BuildingType.MATERIAL_FACTORY, 1);
        levels.put(BuildingType.INDUSTRY, 1);

        PlanetEconomyService.EnergyBalance energy = economyService.calculateEnergyBalance(levels);
        assertEquals(0, energy.production().compareTo(BigDecimal.ZERO));
        assertTrue(energy.consumption().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(0.0, energy.efficiency(), 0.0001);

        Map<ResourceType, BigDecimal> stocks = new EnumMap<>(ResourceType.class);
        for (ResourceType type : ResourceType.values()) {
            stocks.put(type, new BigDecimal("500"));
        }

        PlanetEconomyService.ChainResolution chain = economyService.resolveProductionChain(
                planet, levels, stocks, BigDecimal.valueOf(energy.efficiency()), BigDecimal.ONE
        );

        for (ResourceType type : ResourceType.values()) {
            assertEquals(
                    0,
                    chain.effectiveProductionPerHour().get(type).compareTo(BigDecimal.ZERO),
                    type + " deveria estar paralisado sem energia"
            );
        }
    }

    @Test
    @DisplayName("Com metade da energia necessária, a produção base deve cair pela metade")
    void shouldHalveProductionWhenEnergyIsHalf() {
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        levels.put(BuildingType.WATER_TREATMENT_PLANT, 1); // base WATER = 60/h

        Map<ResourceType, BigDecimal> stocks = Map.of(ResourceType.WATER, new BigDecimal("100"));

        PlanetEconomyService.ChainResolution chain = economyService.resolveProductionChain(
                planet, levels, stocks, new BigDecimal("0.5"), BigDecimal.ONE
        );

        BigDecimal waterProd = chain.effectiveProductionPerHour()
                .get(ResourceType.WATER)
                .setScale(2, RoundingMode.HALF_UP);
        assertEquals(new BigDecimal("30.00"), waterProd);
    }

    @Test
    @DisplayName("Quando WATER = 0 e produção cobre apenas parte do consumo, a camada 2 deve colapsar proporcionalmente")
    void shouldCollapseLayerTwoProportionallyWhenWaterStockIsEmpty() {
        // Sem WATER_TREATMENT_PLANT: produção de WATER = 0, consumo > 0
        // Com estoque zerado de WATER, supplyRatio(WATER) = 0 -> FOOD e MINERALS param completamente
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        levels.put(BuildingType.HYDROPONIC_FARM, 1);
        levels.put(BuildingType.MINING_COMPLEX, 1);

        Map<ResourceType, BigDecimal> emptyWaterStock = new EnumMap<>(ResourceType.class);
        emptyWaterStock.put(ResourceType.WATER, BigDecimal.ZERO);
        emptyWaterStock.put(ResourceType.FOOD, new BigDecimal("100"));
        emptyWaterStock.put(ResourceType.MINERALS, new BigDecimal("100"));

        PlanetEconomyService.ChainResolution chain = economyService.resolveProductionChain(
                planet, levels, emptyWaterStock, BigDecimal.ONE, BigDecimal.ONE
        );

        assertEquals(0, chain.supplyRatios().get(ResourceType.WATER).compareTo(BigDecimal.ZERO));
        assertEquals(0, chain.effectiveProductionPerHour().get(ResourceType.FOOD).compareTo(BigDecimal.ZERO));
        assertEquals(0, chain.effectiveProductionPerHour().get(ResourceType.MINERALS).compareTo(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("Com estoque de WATER positivo, a camada 2 produz a 100% mesmo sem WATER_TREATMENT_PLANT")
    void shouldMaintainFullProductionWhileWaterStockRemainsPositive() {
        Map<BuildingType, Integer> levels = new EnumMap<>(BuildingType.class);
        levels.put(BuildingType.HYDROPONIC_FARM, 1); // 60 FOOD/h
        levels.put(BuildingType.MINING_COMPLEX, 1);  // 55 MINERALS/h

        Map<ResourceType, BigDecimal> positiveStock = Map.of(
                ResourceType.WATER, new BigDecimal("50")
        );

        PlanetEconomyService.ChainResolution chain = economyService.resolveProductionChain(
                planet, levels, positiveStock, BigDecimal.ONE, BigDecimal.ONE
        );

        assertEquals(0, chain.supplyRatios().get(ResourceType.WATER).compareTo(BigDecimal.ONE));
        assertEquals(0, chain.effectiveProductionPerHour().get(ResourceType.FOOD).compareTo(new BigDecimal("60")));
        assertEquals(0, chain.effectiveProductionPerHour().get(ResourceType.MINERALS).compareTo(new BigDecimal("55")));
    }

    @Test
    @DisplayName("Moral 0 e corrupção 100% nunca zeram a produção sozinhas (piso de 50% do productionFactor)")
    void shouldNeverZeroProductionFromMoraleAndCorruptionAlone() {
        planet.setMorale(BigDecimal.ZERO);
        planet.setCorruption(BigDecimal.ONE);

        BigDecimal factor = economyService.calculateProductionFactor(planet);
        assertEquals(0, factor.compareTo(new BigDecimal("0.50")));

        Map<BuildingType, Integer> levels = Map.of(BuildingType.WATER_TREATMENT_PLANT, 1); // 60 WATER/h
        PlanetEconomyService.ChainResolution chain = economyService.resolveProductionChain(
                planet, levels, Map.of(), BigDecimal.ONE, factor
        );

        BigDecimal waterProd = chain.effectiveProductionPerHour()
                .get(ResourceType.WATER)
                .setScale(2, RoundingMode.HALF_UP);
        assertEquals(new BigDecimal("30.00"), waterProd);
    }
}