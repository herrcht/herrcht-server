package io.github.herrcht.apps.game.web;

import io.github.herrcht.apps.game.domain.*;
import io.github.herrcht.apps.game.service.BuildingCatalog;
import io.github.herrcht.apps.game.service.PlanetEconomyService;
import io.github.herrcht.apps.game.service.PlanetService;
import io.github.herrcht.apps.game.web.dto.PlanetStateResponse;
import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanetControllerTest {

    @Mock
    private PlanetService planetService;

    private BuildingCatalog buildingCatalog;
    private PlanetController controller;

    @BeforeEach
    void setUp() {
        buildingCatalog = new BuildingCatalog();
        controller = new PlanetController(planetService, buildingCatalog);
    }

    @Test
    @DisplayName("Should map capital snapshot and building upgrade snapshot to PlanetStateResponse including corruption, administrative and chain metrics")
    void shouldReturnMappedPlanetState() {
        UUID userId = UUID.randomUUID();
        UUID planetId = UUID.randomUUID();
        Instant now = Instant.now();

        AuthenticatedUser principal = new AuthenticatedUser(
                User.builder()
                        .id(userId)
                        .nickname("Imperador")
                        .email("imp@herrcht.io")
                        .passwordHash("hash")
                        .build()
        );

        Civilization civ = new Civilization(userId, new BigDecimal("500"), now);
        civ.setCapitalPlanetId(planetId);
        Planet planet = new Planet(planetId, userId, "Primeira Colônia", new BigDecimal("100"), now);
        planet.setCorruption(new BigDecimal("0.2000"));

        BigDecimal productionFactor = new BigDecimal("0.8875");
        PlanetEconomyService.AdministrativeBalance adminBalance = new PlanetEconomyService.AdministrativeBalance(
                new BigDecimal("100.0000"),
                new BigDecimal("125.0000"),
                new BigDecimal("0.8000")
        );
        PlanetEconomyService.ChainResolution chain = new PlanetEconomyService.ChainResolution(
                Map.of(ResourceType.FOOD, new BigDecimal("45.0000")),
                Map.of(ResourceType.FOOD, new BigDecimal("5.0000")),
                Map.of(ResourceType.FOOD, new BigDecimal("0.7500"))
        );

        PlanetService.PlanetSnapshot snapshot = new PlanetService.PlanetSnapshot(
                civ,
                planet,
                true,
                1.0,
                productionFactor,
                List.of(new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                        new BigDecimal("300"), new BigDecimal("60"), new BigDecimal("5"), new BigDecimal("1000"))),
                Map.of(BuildingType.ADMINISTRATIVE_CENTER, 1),
                new PlanetEconomyService.EnergyBalance(new BigDecimal("40.0000"),
                        new BigDecimal("5.0000"),
                        new BigDecimal("35.0000"),
                        1.0),
                adminBalance,
                new PlanetEconomyService.WorkforceSummary(
                        new BigDecimal("250"), new BigDecimal("50"), new BigDecimal("50"),
                        0.5, new BigDecimal("7.5"), new BigDecimal("5.625")),
                chain,
                List.of(new ScheduledEvent(UUID.randomUUID(), planetId, EventType.BUILDING_COMPLETE,
                        "{\"buildingType\":\"WAREHOUSE\"}", now.plusSeconds(30), now)),
                now
        );

        when(planetService.getOrInitializeCapital(userId)).thenReturn(snapshot);
        when(planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE)).thenReturn(snapshot);

        ResponseEntity<PlanetStateResponse> capitalRes = controller.getCapital(principal);
        assertEquals(HttpStatus.OK, capitalRes.getStatusCode());
        assertNotNull(capitalRes.getBody());

        PlanetStateResponse body = capitalRes.getBody();
        assertEquals("Primeira Colônia", body.planet().name());
        assertTrue(body.planet().isCapital());
        assertEquals(new BigDecimal("0.2000"), body.planet().corruption());
        assertEquals(productionFactor, body.productionFactor());
        assertEquals(new BigDecimal("100.0000"), body.administrative().capacity());
        assertEquals(new BigDecimal("125.0000"), body.administrative().complexity());
        assertEquals(new BigDecimal("0.8000"), body.administrative().efficiency());
        assertEquals(BuildingType.values().length, body.buildings().size());
        assertEquals(1, body.pendingEvents().size());

        // Valida que o ResourceDto usa os números reais do ChainResolution
        PlanetStateResponse.ResourceDto foodDto = body.resources().getFirst();
        assertEquals(ResourceType.FOOD, foodDto.type());
        assertEquals(new BigDecimal("60"), foodDto.productionPerHour());
        assertEquals(new BigDecimal("45.0000"), foodDto.effectiveProductionPerHour());
        assertEquals(new BigDecimal("40.0000"), foodDto.netPerHour()); // 45.0000 - 5
        assertEquals(new BigDecimal("0.7500"), foodDto.supplyRatio());

        ResponseEntity<PlanetStateResponse> upgradeRes = controller.upgradeBuilding(
                principal, planetId, BuildingType.WAREHOUSE);
        assertEquals(HttpStatus.OK, upgradeRes.getStatusCode());
        assertEquals(planetId, upgradeRes.getBody().planet().id());
    }
}