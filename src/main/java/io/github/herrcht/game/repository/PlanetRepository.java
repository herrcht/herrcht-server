package io.github.herrcht.game.repository;

import io.github.herrcht.game.domain.Planet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlanetRepository extends JpaRepository<Planet, UUID> {
    List<Planet> findAllByCivilizationUserId(UUID civilizationUserId);
    Optional<Planet> findByIdAndCivilizationUserId(UUID id, UUID civilizationUserId);
}