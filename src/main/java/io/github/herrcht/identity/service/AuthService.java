package io.github.herrcht.identity.service;

import io.github.herrcht.identity.domain.UserEntity;
import io.github.herrcht.identity.exception.EmailAlreadyInUseException;
import io.github.herrcht.identity.exception.NicknameAlreadyInUseException;
import io.github.herrcht.identity.exception.RegistrationDisabledException;
import io.github.herrcht.identity.repository.UserRepository;
import io.github.herrcht.identity.web.dto.AuthUserResponse;
import io.github.herrcht.identity.web.dto.ChangeNickname;
import io.github.herrcht.identity.web.dto.RegisterRequest;
import io.github.herrcht.identity.web.dto.UserProfileResponse;
import io.github.herrcht.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final ServerProperties serverProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public AuthUserResponse register(RegisterRequest request) {
        if (!serverProperties.isRegistrationEnabled()) {
            throw new RegistrationDisabledException();
        }
        String normalizedNickname = request.nickname().trim();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyInUseException();
        }

        if (userRepository.existsByNickname(normalizedNickname)) {
            throw new NicknameAlreadyInUseException();
        }

        UserEntity user = UserEntity.builder()
                .nickname(normalizedNickname)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .build();

        UserEntity saved = userRepository.save(user);
        return new AuthUserResponse(saved.getId(), saved.getNickname(), saved.getEmail());
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return UserProfileResponse.from(user);
    }

    @Transactional
    public UserProfileResponse changeNickname(UUID userId, ChangeNickname request) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        String normalizedNickname = request.nickname().trim();
        if (!user.getNickname().equals(normalizedNickname)
                && userRepository.existsByNickname(normalizedNickname)) {
            throw new NicknameAlreadyInUseException();
        }

        user.setNickname(normalizedNickname);
        UserEntity saved = userRepository.save(user);
        return UserProfileResponse.from(saved);
    }
}