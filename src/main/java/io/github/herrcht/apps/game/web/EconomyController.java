package io.github.herrcht.apps.game.web;

import io.github.herrcht.apps.game.service.BuildingCatalog;
import io.github.herrcht.apps.game.web.dto.EconomyCoefficientsResponse;
import io.github.herrcht.apps.shared.config.GameProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/economy")
@RequiredArgsConstructor
public class EconomyController {

    private final BuildingCatalog buildingCatalog;
    private final GameProperties gameProperties;

    @GetMapping("/coefficients")
    public ResponseEntity<EconomyCoefficientsResponse> getCoefficients() {
        return ResponseEntity.ok(EconomyCoefficientsResponse.from(buildingCatalog, gameProperties));
    }
}