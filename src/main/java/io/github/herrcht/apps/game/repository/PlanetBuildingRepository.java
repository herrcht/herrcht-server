package io.github.herrcht.apps.game.repository;

import io.github.herrcht.apps.game.domain.BuildingType;
import io.github.herrcht.apps.game.domain.PlanetBuilding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlanetBuildingRepository extends JpaRepository<PlanetBuilding, UUID> {
    List<PlanetBuilding> findAllByPlanetId(UUID planetId);
    Optional<PlanetBuilding> findByPlanetIdAndBuildingType(UUID planetId, BuildingType buildingType);
}