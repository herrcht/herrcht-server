package io.github.herrcht.game.web;

import io.github.herrcht.game.service.BuildingCatalog;
import io.github.herrcht.game.web.dto.EconomyCoefficientsResponse;
import io.github.herrcht.shared.config.GameProperties;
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