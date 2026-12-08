package io.github.herrcht.planet.repository;

import io.github.herrcht.planet.domain.Planet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanetRepository extends JpaRepository<Planet, UUID> {
    List<Planet> findAllByCivilizationUserId(UUID civilizationUserId);
    Optional<Planet> findByIdAndCivilizationUserId(UUID id, UUID civilizationUserId);
}