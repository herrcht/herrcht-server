package io.github.herrcht.apps.iam.repository;

import io.github.herrcht.apps.iam.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByNickname(String nickname);

    boolean existsByRoleId(UUID roleId);

    Page<User> findByNicknameContainingIgnoreCaseOrEmailContainingIgnoreCase(
            String nickname,
            String email,
            Pageable pageable
    );

    Optional<User> findByNicknameIgnoreCase(String nickname);

    boolean existsByNicknameIgnoreCase(String nickname);

    Optional<User> findByEmailIgnoreCase(String email);
}