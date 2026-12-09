package io.github.herrcht.planet.web;

import io.github.herrcht.planet.service.BuildingCatalog;
import io.github.herrcht.planet.web.dto.EconomyCoefficientsResponse;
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

    @GetMapping("/coefficients")
    public ResponseEntity<EconomyCoefficientsResponse> getCoefficients() {
        return ResponseEntity.ok(EconomyCoefficientsResponse.from(buildingCatalog));
    }
}