package io.github.herrcht.apps.game.service;

import io.github.herrcht.apps.game.domain.*;
import io.github.herrcht.apps.game.exception.PlanetDomainException;
import io.github.herrcht.apps.game.repository.*;
import io.github.herrcht.apps.shared.config.GameProperties;
import io.github.herrcht.apps.shared.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlanetServiceTest {

    @Mock private CivilizationRepository civilizationRepository;
    @Mock private PlanetRepository planetRepository;
    @Mock private PlanetResourceRepository resourceRepository;
    @Mock private PlanetBuildingRepository buildingRepository;
    @Mock private ScheduledEventRepository eventRepository;
    @Mock private PlanetEconomyService economyService;
    @Mock
    private ColonyNameGeneratorService nameGeneratorService;

    private GameProperties gameProperties;
    private BuildingCatalog catalog;
    private PlanetService planetService;

    @BeforeEach
    void setUp() {
        gameProperties = new GameProperties();
        gameProperties.getStarter().setBuildings(List.of("ADMINISTRATIVE_CENTER", "INVALID_BUILDING_NAME"));
        gameProperties.sanitize();
        catalog = new BuildingCatalog();

        // Defaults seguros para buildSnapshot() quando economyService é @Mock
        lenient().when(economyService.calculateEnergyBalance(any()))
                .thenReturn(new PlanetEconomyService.EnergyBalance(
                        new BigDecimal("40.0000"),
                        new BigDecimal("10.0000"),
                        new BigDecimal("30.0000"),
                        1.0));
        lenient().when(economyService.calculateProductionFactor(any()))
                .thenReturn(BigDecimal.ONE);
        lenient().when(economyService.resolveProductionChain(any(), any(), any(), any(), any()))
                .thenReturn(new PlanetEconomyService.ChainResolution(Map.of(), Map.of(), Map.of()));
        lenient().when(economyService.calculateAdministrativeBalance(any()))
                .thenReturn(new PlanetEconomyService.AdministrativeBalance(
                        new BigDecimal("100.0000"), new BigDecimal("50.0000"), BigDecimal.ONE));

        planetService = new PlanetService(
                gameProperties, catalog, civilizationRepository, planetRepository,
                resourceRepository, buildingRepository, eventRepository, economyService,
                nameGeneratorService);
    }

    @Test
    @DisplayName("Should auto-initialize civilization and capital game with generated name on first access")
    void shouldInitializeCivilizationAndCapitalOnFirstAccess() {
        UUID userId = UUID.randomUUID();
        when(civilizationRepository.findById(userId)).thenReturn(Optional.empty());
        when(civilizationRepository.save(any(Civilization.class))).thenAnswer(inv -> inv.getArgument(0));
        when(nameGeneratorService.generateName()).thenReturn("Nova Prime");
        when(planetRepository.findAllByCivilizationUserId(userId)).thenAnswer(inv -> {
            Planet p = new Planet(UUID.randomUUID(), userId, "Nova Prime", new BigDecimal("100"), Instant.now());
            return List.of(p);
        });
        when(eventRepository.findAllByTargetIdAndStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(any(), any(), any()))
                .thenReturn(List.of());
        when(eventRepository.findAllByTargetIdAndStatusOrderByExecuteAtAsc(any(), any())).thenReturn(List.of());

        PlanetService.PlanetSnapshot snapshot = planetService.getOrInitializeCapital(userId);

        assertNotNull(snapshot);
        assertEquals(userId, snapshot.civilization().getUserId());
        assertEquals("Nova Prime", snapshot.planet().getName());
        verify(nameGeneratorService).generateName();
        verify(planetRepository, times(2)).save(argThat(p -> "Nova Prime".equals(p.getName())));
        verify(buildingRepository, times(BuildingType.values().length)).save(any(PlanetBuilding.class));
        verify(resourceRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("Should re-initialize capital colony if civilization exists without planets")
    void shouldReinitializeCapitalWhenCivilizationHasNoPlanets() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        Civilization existingCiv = new Civilization(userId, new BigDecimal("500"), now);

        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(existingCiv));
        when(nameGeneratorService.generateName()).thenReturn("Helios IV");
        Planet created = new Planet(UUID.randomUUID(), userId, "Helios IV", new BigDecimal("100"), now);
        when(planetRepository.findAllByCivilizationUserId(userId))
                .thenReturn(List.of())
                .thenReturn(List.of(created));

        PlanetService.PlanetSnapshot snapshot = planetService.getOrInitializeCapital(userId);

        assertEquals("Helios IV", snapshot.planet().getName());
        verify(nameGeneratorService).generateName();
    }

    @Test
    @DisplayName("Should load existing civilization and capital game and process due events")
    void shouldLoadExistingCapitalAndProcessDueEvents() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        civ.setCapitalPlanetId(planetId);
        Planet planet = new Planet(planetId, userId, "Capital", new BigDecimal("100"), now);

        ScheduledEvent dueEvent = new ScheduledEvent(UUID.randomUUID(), planetId,
                EventType.BUILDING_COMPLETE, "{\"buildingType\":\"WAREHOUSE\",\"targetLevel\":1}", now.minusSeconds(5), now.minusSeconds(30));

        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(planetRepository.findAllByCivilizationUserId(userId)).thenReturn(List.of(planet));
        when(eventRepository.findAllByTargetIdAndStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(eq(planetId), eq(EventStatus.PENDING), any()))
                .thenReturn(List.of(dueEvent));
        when(eventRepository.findById(dueEvent.getId()))
                .thenReturn(Optional.of(dueEvent));
        when(buildingRepository.findByPlanetIdAndBuildingType(planetId, BuildingType.WAREHOUSE))
                .thenReturn(Optional.empty());

        PlanetService.PlanetSnapshot snapshot = planetService.getOrInitializeCapital(userId);

        assertTrue(snapshot.isCapital());
        assertEquals(EventStatus.PROCESSED, dueEvent.getStatus());
        verify(buildingRepository).save(any(PlanetBuilding.class));
        verifyNoInteractions(nameGeneratorService);
    }

    @Test
    @DisplayName("Should fallback to first game when capitalPlanetId is null")
    void shouldFallbackWhenCapitalIdIsNull() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        Planet planet = new Planet(planetId, userId, "Colônia Sobrevivente", new BigDecimal("100"), now);

        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(planetRepository.findAllByCivilizationUserId(userId)).thenReturn(List.of(planet));

        PlanetService.PlanetSnapshot snapshot = planetService.getOrInitializeCapital(userId);

        assertFalse(snapshot.isCapital());
        assertEquals(planetId, snapshot.planet().getId());
    }

    @Test
    @DisplayName("Should start building upgrade, debit resources and schedule BUILDING_COMPLETE")
    void shouldStartBuildingUpgradeSuccessfully() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        Civilization civ = new Civilization(userId, new BigDecimal("1000"), now);
        Planet planet = new Planet(planetId, userId, "Terra", new BigDecimal("100"), now);

        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(planetRepository.findByIdAndCivilizationUserId(planetId, userId)).thenReturn(Optional.of(planet));
        when(eventRepository.existsByTargetIdAndEventTypeAndStatus(planetId, EventType.BUILDING_COMPLETE, EventStatus.PENDING))
                .thenReturn(false);
        when(economyService.loadBuildingLevels(planetId)).thenReturn(Map.of(
                BuildingType.ADMINISTRATIVE_CENTER, 1,
                BuildingType.WAREHOUSE, 0
        ));
        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MATERIALS,
                        new BigDecimal("500"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000")),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MINERALS,
                        new BigDecimal("500"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000")),
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                        new BigDecimal("500"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000"))
        ));

        planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE);

        assertEquals(new BigDecimal("950"), civ.getCredits());
        verify(eventRepository).save(argThat(ev ->
                ev.getEventType() == EventType.BUILDING_COMPLETE &&
                        ev.getPayload().contains("WAREHOUSE")));
    }

    @Test
    @DisplayName("Should throw PlanetDomainException with expected RFC 9457 ErrorCode on invalid upgrade")
    void shouldValidateBuildingUpgradeDomainErrors() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        // 1. Civilization not found -> CIVILIZATION_NOT_FOUND
        when(civilizationRepository.findById(userId)).thenReturn(Optional.empty());
        PlanetDomainException ex1 = assertThrows(PlanetDomainException.class,
                () -> planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE));
        assertEquals(ErrorCode.CIVILIZATION_NOT_FOUND, ex1.getErrorCode());

        // 2. Planet not found -> PLANET_NOT_FOUND
        Civilization civ = new Civilization(userId, new BigDecimal("10"), now);
        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(planetRepository.findByIdAndCivilizationUserId(planetId, userId)).thenReturn(Optional.empty());
        PlanetDomainException ex2 = assertThrows(PlanetDomainException.class,
                () -> planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE));
        assertEquals(ErrorCode.PLANET_NOT_FOUND, ex2.getErrorCode());

        // 3. Upgrade already in progress -> BUILDING_UPGRADE_IN_PROGRESS
        Planet planet = new Planet(planetId, userId, "Terra", new BigDecimal("100"), now);
        when(planetRepository.findByIdAndCivilizationUserId(planetId, userId)).thenReturn(Optional.of(planet));
        when(eventRepository.existsByTargetIdAndEventTypeAndStatus(planetId, EventType.BUILDING_COMPLETE, EventStatus.PENDING))
                .thenReturn(true);
        PlanetDomainException ex3 = assertThrows(PlanetDomainException.class,
                () -> planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE));
        assertEquals(ErrorCode.BUILDING_UPGRADE_IN_PROGRESS, ex3.getErrorCode());

        // 4. Insufficient credits -> INSUFFICIENT_CREDITS
        when(eventRepository.existsByTargetIdAndEventTypeAndStatus(planetId, EventType.BUILDING_COMPLETE, EventStatus.PENDING))
                .thenReturn(false);
        when(economyService.loadBuildingLevels(planetId)).thenReturn(Map.of(BuildingType.WAREHOUSE, 0));
        PlanetDomainException ex4 = assertThrows(PlanetDomainException.class,
                () -> planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE));
        assertEquals(ErrorCode.INSUFFICIENT_CREDITS, ex4.getErrorCode());

        // 5. Insufficient resource -> INSUFFICIENT_RESOURCE
        civ.setCredits(new BigDecimal("1000"));
        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(
                new PlanetResource(UUID.randomUUID(), planetId, ResourceType.MATERIALS,
                        new BigDecimal("1"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000"))
        ));
        PlanetDomainException ex5 = assertThrows(PlanetDomainException.class,
                () -> planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE));
        assertEquals(ErrorCode.INSUFFICIENT_RESOURCE, ex5.getErrorCode());
    }

    @Test
    @DisplayName("Should handle already processed events, existing buildings, RESOURCE_DEPLETED and invalid payloads")
    void shouldHandleAllSingleEventBranches() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();
        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        Planet planet = new Planet(planetId, userId, "Terra", new BigDecimal("100"), now);

        ScheduledEvent processed = new ScheduledEvent(UUID.randomUUID(), planetId, EventType.RESOURCE_DEPLETED, "{}", now, now);
        processed.setStatus(EventStatus.PROCESSED);
        when(eventRepository.findById(processed.getId())).thenReturn(Optional.of(processed));
        planetService.processSingleEvent(civ, planet, processed);
        verify(economyService, never()).materializeUntil(any(), any(), any());

        ScheduledEvent depletion = new ScheduledEvent(UUID.randomUUID(), planetId, EventType.RESOURCE_DEPLETED, "{}", now, now);
        when(eventRepository.findById(depletion.getId())).thenReturn(Optional.of(depletion));
        planetService.processSingleEvent(civ, planet, depletion);
        assertEquals(EventStatus.PROCESSED, depletion.getStatus());

        PlanetBuilding existing = new PlanetBuilding(UUID.randomUUID(), planetId, BuildingType.HOUSING, 2);
        when(buildingRepository.findByPlanetIdAndBuildingType(planetId, BuildingType.HOUSING))
                .thenReturn(Optional.of(existing));
        ScheduledEvent upgrade = new ScheduledEvent(UUID.randomUUID(), planetId, EventType.BUILDING_COMPLETE,
                "{\"buildingType\":\"HOUSING\"}", now, now);
        when(eventRepository.findById(upgrade.getId())).thenReturn(Optional.of(upgrade));
        planetService.processSingleEvent(civ, planet, upgrade);
        assertEquals(3, existing.getLevel());

        ScheduledEvent broken = new ScheduledEvent(UUID.randomUUID(), planetId, EventType.BUILDING_COMPLETE,
                "{\"invalid\":true}", now, now);
        when(eventRepository.findById(broken.getId())).thenReturn(Optional.of(broken));
        assertThrows(IllegalStateException.class, () -> planetService.processSingleEvent(civ, planet, broken));
    }

    @Test
    @DisplayName("Should rename owned game and return updated snapshot")
    void shouldRenamePlanetSuccessfully() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        civ.setCapitalPlanetId(planetId);
        Planet planet = new Planet(planetId, userId, "Old Name", new BigDecimal("100"), now);

        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(planetRepository.findByIdAndCivilizationUserId(planetId, userId)).thenReturn(Optional.of(planet));

        PlanetService.PlanetSnapshot snapshot = planetService.renamePlanet(userId, planetId, "  New Horizon  ");

        assertEquals("New Horizon", snapshot.planet().getName());
        verify(planetRepository, atLeastOnce()).save(planet);
    }

    @Test
    @DisplayName("Should throw PLANET_NOT_FOUND when renaming unowned or nonexistent game")
    void shouldFailRenamingUnownedPlanet() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(planetRepository.findByIdAndCivilizationUserId(planetId, userId)).thenReturn(Optional.empty());

        PlanetDomainException ex = assertThrows(PlanetDomainException.class,
                () -> planetService.renamePlanet(userId, planetId, "New Horizon"));
        assertEquals(ErrorCode.PLANET_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    @DisplayName("Should populate productionFactor and ChainResolution in PlanetSnapshot when loading capital")
    void shouldPopulateChainAndProductionFactorInSnapshot() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        civ.setCapitalPlanetId(planetId);
        Planet planet = new Planet(planetId, userId, "Capital", new BigDecimal("100"), now);
        planet.setCorruption(new BigDecimal("0.1500"));

        PlanetResource water = new PlanetResource(UUID.randomUUID(), planetId, ResourceType.WATER,
                new BigDecimal("200.0000"), new BigDecimal("60.0000"), new BigDecimal("20.0000"), new BigDecimal("1000.0000"));

        BigDecimal expectedFactor = new BigDecimal("0.9000");
        PlanetEconomyService.EnergyBalance expectedEnergy = new PlanetEconomyService.EnergyBalance(
                new BigDecimal("40.0000"),
                new BigDecimal("10.0000"),
                new BigDecimal("30.0000"),
                1.0);
        PlanetEconomyService.ChainResolution expectedChain = new PlanetEconomyService.ChainResolution(
                Map.of(ResourceType.WATER, new BigDecimal("54.0000")),
                Map.of(ResourceType.WATER, new BigDecimal("20.0000")),
                Map.of(ResourceType.WATER, BigDecimal.ONE)
        );

        when(civilizationRepository.findById(userId)).thenReturn(Optional.of(civ));
        when(planetRepository.findAllByCivilizationUserId(userId)).thenReturn(List.of(planet));
        when(eventRepository.findAllByTargetIdAndStatusAndExecuteAtLessThanEqualOrderByExecuteAtAsc(
                eq(planetId), eq(EventStatus.PENDING), any())).thenReturn(List.of());
        when(resourceRepository.findAllByPlanetId(planetId)).thenReturn(List.of(water));
        when(economyService.loadBuildingLevels(planetId)).thenReturn(Map.of(BuildingType.WATER_TREATMENT_PLANT, 1));
        when(economyService.calculateEnergyBalance(any())).thenReturn(expectedEnergy);
        when(economyService.calculateProductionFactor(planet)).thenReturn(expectedFactor);
        when(economyService.resolveProductionChain(
                eq(planet),
                any(),
                eq(Map.of(ResourceType.WATER, new BigDecimal("200.0000"))),
                eq(BigDecimal.valueOf(expectedEnergy.efficiency())),
                eq(expectedFactor)
        )).thenReturn(expectedChain);

        PlanetService.PlanetSnapshot snapshot = planetService.getOrInitializeCapital(userId);

        assertEquals(expectedFactor, snapshot.productionFactor());
        assertEquals(expectedChain, snapshot.chain());
        assertEquals(new BigDecimal("0.1500"), snapshot.planet().getCorruption());
    }
}