package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.*;
import io.github.herrcht.apps.game.repository.PlanetBuildingRepository;
import io.github.herrcht.apps.game.repository.PlanetResourceRepository;
import io.github.herrcht.apps.game.repository.ScheduledEventRepository;
import io.github.herrcht.apps.shared.config.GameProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlanetEconomyServiceTest {

    @Mock
    private PlanetResourceRepository resourceRepository;

    @Mock
    private PlanetBuildingRepository buildingRepository;

    @Mock
    private ScheduledEventRepository eventRepository;

    private GameProperties gameProperties;
    private BuildingCatalog catalog;
    private PlanetEconomyService economyService;

    private UUID userId;
    private UUID planetId;
    private Instant baseTime;
    private Civilization civilization;
    private Planet planet;

    @BeforeEach
    void setUp() {
        gameProperties = new GameProperties();
        gameProperties.setAcceleration(1.0);
        catalog = new BuildingCatalog();
        economyService = new PlanetEconomyService(gameProperties, catalog, resourceRepository, buildingRepository, eventRepository);

        userId = UUID.randomUUID();
        planetId = UUID.randomUUID();
        baseTime = Instant.parse("2026-12-07T12:00:00Z");
        civilization = new Civilization(userId, new BigDecimal("500.0000"), baseTime);
        planet = new Planet(planetId, userId, "Terra Nova", new BigDecimal("100.0000"), baseTime);
    }

    @Test
    @DisplayName("Should do nothing when targetTime is not after lastUpdatedAt")
    void shouldSkipWhenTargetTimeIsNotAfterLastUpdate() {
        economyService.materializeUntil(civilization, planet, baseTime);
        economyService.materializeUntil(civilization, planet, baseTime.minusSeconds(10));

        verifyNoInteractions(resourceRepository);
    }

    @Test
    @DisplayName("Should accumulate resources up to storage cap, grow population, earn credits and boost morale")
    void shouldMaterializePositiveEconomyAndCapAtStorage() {
        // Com a cadeia em 4 camadas, a produção efetiva vem dos níveis reais das construções
        when(buildingRepository.findAllByPlanetId(planetId)).thenReturn(List.of(
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.ADMINISTRATIVE_CENTER, 1),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.HOUSING, 1),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.POWER_PLANT, 3), // 120 energia (sem déficit)
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.WATER_TREATMENT_PLANT, 2),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.HYDROPONIC_FARM, 2),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.MINING_COMPLEX, 1),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.MATERIAL_FACTORY, 1),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.MARKET, 1)
        ));

        PlanetResource food = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                new BigDecimal("990.0000"), new BigDecimal("100.0000"), new BigDecimal("10.0000"), new BigDecimal("1000.0000"));
        PlanetResource water = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                new BigDecimal("1200.0000"), new BigDecimal("10.0000"), new BigDecimal("5.0000"), new BigDecimal("1000.0000"));
        PlanetResource materials = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MATERIALS,
                new BigDecimal("200.0000"), new BigDecimal("50.0000"), BigDecimal.ZERO, new BigDecimal("1000.0000"));
        PlanetResource minerals = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MINERALS,
                new BigDecimal("100.0000"), new BigDecimal("20.0000"), BigDecimal.ZERO, new BigDecimal("1000.0000"));

        when(resourceRepository.findAllByPlanetId(planetId))
                .thenReturn(new ArrayList<>(List.of(food, water, materials, minerals)));

        Instant oneHourLater = baseTime.plusSeconds(3600);
        economyService.materializeUntil(civilization, planet, oneHourLater);

        // Todos os recursos com produção real > consumo acumulam (FOOD trava no teto 1000)
        assertEquals(new BigDecimal("1000.0000"), food.getAmount());
        assertTrue(water.getAmount().compareTo(new BigDecimal("1200.0000")) > 0);
        assertTrue(materials.getAmount().compareTo(new BigDecimal("200.0000")) > 0);
        assertTrue(planet.getPopulation().compareTo(new BigDecimal("100.0000")) > 0);
        assertTrue(civilization.getCredits().compareTo(new BigDecimal("500.0000")) > 0);
        assertEquals(new BigDecimal("100.00"), planet.getMorale());
        assertEquals(oneHourLater, planet.getLastUpdatedAt());
    }

    @Test
    @DisplayName("Should clamp depleted resources at zero, decay population and penalize morale on deficit")
    void shouldHandleEnergyDeficitAndStarvation() {
        // Sem usina energética e sem construções geradoras de emprego -> déficit de energia (piso 0.25) e 0 vagas
        when(buildingRepository.findAllByPlanetId(planetId)).thenReturn(List.of(
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.WAREHOUSE, 2)
        ));

        PlanetResource food = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                new BigDecimal("5.0000"), BigDecimal.ZERO, new BigDecimal("50.0000"), new BigDecimal("500.0000"));
        PlanetResource water = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("50.0000"), new BigDecimal("500.0000"));
        PlanetResource materials = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MATERIALS,
                new BigDecimal("100.0000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.0000"));
        PlanetResource minerals = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MINERALS,
                new BigDecimal("100.0000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.0000"));

        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(food, water, materials, minerals));

        economyService.materializeUntil(civilization, planet, baseTime.plusSeconds(3600));

        assertEquals(new BigDecimal("0.0000"), food.getAmount());
        assertEquals(new BigDecimal("0.0000"), water.getAmount());
        assertTrue(planet.getPopulation().compareTo(new BigDecimal("100.0000")) < 0);
        assertEquals(new BigDecimal("0.00"), planet.getMorale());
        // Sem vagas de emprego (0) -> zero créditos ganhos
        assertEquals(new BigDecimal("500.0000"), civilization.getCredits());
    }

    @Test
    @DisplayName("Should keep population stable when housing is full or population is zero")
    void shouldNotGrowPopulationBeyondHousingCapOrWhenZero() {
        planet.setPopulation(BigDecimal.ZERO);
        when(buildingRepository.findAllByPlanetId(planetId)).thenReturn(List.of());

        PlanetResource food = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                new BigDecimal("100.0000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.0000"));
        PlanetResource water = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                new BigDecimal("100.0000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.0000"));

        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(food, water));

        economyService.materializeUntil(civilization, planet, baseTime.plusSeconds(3600));

        assertEquals(new BigDecimal("0.0000"), planet.getPopulation());
    }

    @Test
    @DisplayName("Should recalculate rates and apply minimum storage capacity floor of 500")
    void shouldRecalculateRatesWithMinimumStorageFloor() {
        when(buildingRepository.findAllByPlanetId(planetId)).thenReturn(List.of(
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.HYDROPONIC_FARM, 1),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.WAREHOUSE, 0)
        ));

        PlanetResource food = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        PlanetResource water = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(food, water));

        economyService.recalculateRates(planet);

        assertEquals(new BigDecimal("60.0000"), food.getProductionPerHour());
        assertEquals(new BigDecimal("5.0000"), food.getConsumptionPerHour()); // 100 pop * 0.05
        assertEquals(new BigDecimal("20.0000"), water.getConsumptionPerHour()); // 15 farm + 5 pop
        assertEquals(new BigDecimal("500.0000"), food.getStorageCapacity());
    }

    @Test
    @DisplayName("Should cancel old depletion events and schedule earliest exact depletion event")
    void shouldSyncDepletionEventsAndSelectEarliest() {
        ScheduledEvent oldDepletion = new ScheduledEvent(UUID.randomUUID(), planetId,
                EventType.RESOURCE_DEPLETED, "{}", baseTime.plusSeconds(60), baseTime);
        ScheduledEvent activeBuilding = new ScheduledEvent(UUID.randomUUID(), planetId,
                EventType.BUILDING_COMPLETE, "{}", baseTime.plusSeconds(120), baseTime);

        when(eventRepository.findAllByTargetIdAndStatusOrderByExecuteAtAsc(planetId, EventStatus.PENDING))
                .thenReturn(List.of(oldDepletion, activeBuilding));
        when(buildingRepository.findAllByPlanetId(planetId)).thenReturn(List.of());

        // Food já zerado (ignorado), Water esgota em 2h, Minerals esgota em 1h (mais cedo!), Materials em superávit
        PlanetResource food = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10"), new BigDecimal("500"));
        PlanetResource water = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                new BigDecimal("20"), BigDecimal.ZERO, new BigDecimal("10"), new BigDecimal("500"));
        PlanetResource minerals = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MINERALS,
                new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("10"), new BigDecimal("500"));
        PlanetResource materials = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MATERIALS,
                new BigDecimal("10"), new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("500"));

        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(food, water, minerals, materials));

        economyService.syncDepletionEvents(planet, baseTime);

        assertEquals(EventStatus.CANCELLED, oldDepletion.getStatus());
        assertEquals(EventStatus.PENDING, activeBuilding.getStatus());

        ArgumentCaptor<ScheduledEvent> captor = ArgumentCaptor.forClass(ScheduledEvent.class);
        verify(eventRepository, times(2)).save(captor.capture());

        ScheduledEvent created = captor.getAllValues().get(1);
        assertEquals(EventType.RESOURCE_DEPLETED, created.getEventType());
        assertEquals("{\"resourceType\":\"MINERALS\"}", created.getPayload());
        assertEquals(baseTime.plusSeconds(3600), created.getExecuteAt());
    }

    @Test
    @DisplayName("Should not schedule depletion event when no resource has net deficit")
    void shouldNotScheduleDepletionWhenAllResourcesArePositive() {
        when(eventRepository.findAllByTargetIdAndStatusOrderByExecuteAtAsc(planetId, EventStatus.PENDING))
                .thenReturn(List.of());
        // Com POWER_PLANT + WATER_TREATMENT_PLANT + HYDROPONIC_FARM ativos, toda a cadeia produz acima do consumo
        when(buildingRepository.findAllByPlanetId(planetId)).thenReturn(List.of(
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.POWER_PLANT, 1),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.WATER_TREATMENT_PLANT, 1),
                new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.HYDROPONIC_FARM, 1)
        ));

        PlanetResource water = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                new BigDecimal("100"), new BigDecimal("60"), new BigDecimal("20"), new BigDecimal("500"));
        PlanetResource food = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                new BigDecimal("100"), new BigDecimal("60"), new BigDecimal("10"), new BigDecimal("500"));
        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(water, food));

        economyService.syncDepletionEvents(planet, baseTime);

        verify(eventRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should return full efficiency when energy consumption is zero")
    void shouldCalculateEnergyBalanceWithZeroConsumption() {
        PlanetEconomyService.EnergyBalance balance = economyService.calculateEnergyBalance(
                Map.of(BuildingType.POWER_PLANT, 1));
        assertEquals(new BigDecimal("40.0000"), balance.production());
        assertEquals(new BigDecimal("0.0000"), balance.consumption());
        assertEquals(new BigDecimal("40.0000"), balance.net());
        assertEquals(1.0, balance.efficiency());
    }
}