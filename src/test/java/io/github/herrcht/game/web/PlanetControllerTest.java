package io.github.herrcht.game.web;

import io.github.herrcht.game.domain.*;
import io.github.herrcht.game.service.BuildingCatalog;
import io.github.herrcht.game.service.PlanetEconomyService;
import io.github.herrcht.game.service.PlanetService;
import io.github.herrcht.game.web.dto.PlanetStateResponse;
import io.github.herrcht.iam.AuthenticatedUser;
import io.github.herrcht.iam.domain.User;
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
    @DisplayName("Should map capital snapshot and building upgrade snapshot to PlanetStateResponse")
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

        PlanetService.PlanetSnapshot snapshot = new PlanetService.PlanetSnapshot(
                civ,
                planet,
                true,
                1.0,
                List.of(new PlanetResource(UUID.randomUUID(), planetId, ResourceType.FOOD,
                        new BigDecimal("300"), new BigDecimal("60"), new BigDecimal("5"), new BigDecimal("1000"))),
                Map.of(BuildingType.ADMINISTRATIVE_CENTER, 1),
                new PlanetEconomyService.EnergyBalance(40, 5, 35, 1.0),
                new PlanetEconomyService.WorkforceSummary(
                        new BigDecimal("250"), new BigDecimal("50"), new BigDecimal("50"),
                        0.5, new BigDecimal("7.5"), new BigDecimal("5.625")),
                List.of(new ScheduledEvent(UUID.randomUUID(), planetId, EventType.BUILDING_COMPLETE,
                        "{\"buildingType\":\"WAREHOUSE\"}", now.plusSeconds(30), now)),
                now
        );

        when(planetService.getOrInitializeCapital(userId)).thenReturn(snapshot);
        when(planetService.startBuildingUpgrade(userId, planetId, BuildingType.WAREHOUSE)).thenReturn(snapshot);

        ResponseEntity<PlanetStateResponse> capitalRes = controller.getCapital(principal);
        assertEquals(HttpStatus.OK, capitalRes.getStatusCode());
        assertNotNull(capitalRes.getBody());
        assertEquals("Primeira Colônia", capitalRes.getBody().planet().name());
        assertTrue(capitalRes.getBody().planet().isCapital());
        assertEquals(BuildingType.values().length, capitalRes.getBody().buildings().size());
        assertEquals(1, capitalRes.getBody().pendingEvents().size());

        ResponseEntity<PlanetStateResponse> upgradeRes = controller.upgradeBuilding(
                principal, planetId, BuildingType.WAREHOUSE);
        assertEquals(HttpStatus.OK, upgradeRes.getStatusCode());
        assertEquals(planetId, upgradeRes.getBody().planet().id());
    }
}