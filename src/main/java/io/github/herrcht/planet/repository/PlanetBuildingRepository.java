package io.github.herrcht.planet.repository;

import io.github.herrcht.planet.domain.BuildingType;
import io.github.herrcht.planet.domain.PlanetBuilding;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanetBuildingRepository extends JpaRepository<PlanetBuilding, UUID> {
    List<PlanetBuilding> findAllByPlanetId(UUID planetId);
    Optional<PlanetBuilding> findByPlanetIdAndBuildingType(UUID planetId, BuildingType buildingType);
}