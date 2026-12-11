package io.github.herrcht.iam.service;

import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.EmailAlreadyInUseException;
import io.github.herrcht.iam.exception.NicknameAlreadyInUseException;
import io.github.herrcht.iam.exception.RegistrationDisabledException;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.web.dto.AuthUserResponse;
import io.github.herrcht.iam.web.dto.RegisterRequest;
import io.github.herrcht.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

        User user = User.builder()
                .nickname(normalizedNickname)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .build();

        User saved = userRepository.save(user);
        return new AuthUserResponse(saved.getId(), saved.getNickname(), saved.getEmail());
    }
}