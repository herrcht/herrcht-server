package io.github.herrcht.planet.repository;

import io.github.herrcht.planet.domain.Civilization;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CivilizationRepository extends JpaRepository<Civilization, UUID> {
}