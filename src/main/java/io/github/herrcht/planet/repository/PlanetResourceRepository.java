package io.github.herrcht.planet.repository;

import io.github.herrcht.planet.domain.PlanetResource;
import io.github.herrcht.planet.domain.ResourceType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanetResourceRepository extends JpaRepository<PlanetResource, UUID> {
    List<PlanetResource> findAllByPlanetId(UUID planetId);
    Optional<PlanetResource> findByPlanetIdAndResourceType(UUID planetId, ResourceType resourceType);
}