package io.github.herrcht.game.repository;

import io.github.herrcht.game.domain.PlanetResource;
import io.github.herrcht.game.domain.ResourceType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlanetResourceRepository extends JpaRepository<PlanetResource, UUID> {
    List<PlanetResource> findAllByPlanetId(UUID planetId);
    Optional<PlanetResource> findByPlanetIdAndResourceType(UUID planetId, ResourceType resourceType);
}