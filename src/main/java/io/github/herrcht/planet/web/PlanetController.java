package io.github.herrcht.planet.web;

import io.github.herrcht.identity.AuthenticatedUser;
import io.github.herrcht.planet.domain.BuildingType;
import io.github.herrcht.planet.service.BuildingCatalog;
import io.github.herrcht.planet.service.PlanetService;
import io.github.herrcht.planet.web.dto.ChangePlanet;
import io.github.herrcht.planet.web.dto.PlanetStateResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/planets")
@RequiredArgsConstructor
public class PlanetController {

    private final PlanetService planetService;
    private final BuildingCatalog buildingCatalog;

    @GetMapping("/capital")
    public ResponseEntity<PlanetStateResponse> getCapital(@AuthenticationPrincipal AuthenticatedUser user) {
        PlanetService.PlanetSnapshot snapshot = planetService.getOrInitializeCapital(user.getId());
        return ResponseEntity.ok(PlanetStateResponse.from(snapshot, buildingCatalog));
    }

    @PostMapping("/{planetId}/buildings/{buildingType}/upgrade")
    public ResponseEntity<PlanetStateResponse> upgradeBuilding(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID planetId,
            @PathVariable BuildingType buildingType
    ) {
        PlanetService.PlanetSnapshot snapshot = planetService.startBuildingUpgrade(
                user.getId(), planetId, buildingType);
        return ResponseEntity.ok(PlanetStateResponse.from(snapshot, buildingCatalog));
    }

    @PatchMapping("/{planetId}")
    public ResponseEntity<PlanetStateResponse> renamePlanet(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID planetId,
            @Valid @RequestBody ChangePlanet request
    ) {
        PlanetService.PlanetSnapshot snapshot = planetService.renamePlanet(
                user.getId(), planetId, request.name());
        return ResponseEntity.ok(PlanetStateResponse.from(snapshot, buildingCatalog));
    }
}