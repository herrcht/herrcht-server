package io.github.herrcht.game.repository;

import io.github.herrcht.game.domain.Civilization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CivilizationRepository extends JpaRepository<Civilization, UUID> {
}