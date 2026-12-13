package io.github.herrcht.game.repository;

import io.github.herrcht.game.domain.BuildingType;
import io.github.herrcht.game.domain.PlanetBuilding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlanetBuildingRepository extends JpaRepository<PlanetBuilding, UUID> {
    List<PlanetBuilding> findAllByPlanetId(UUID planetId);
    Optional<PlanetBuilding> findByPlanetIdAndBuildingType(UUID planetId, BuildingType buildingType);
}