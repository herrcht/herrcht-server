package io.github.herrcht.identity;

import io.github.herrcht.identity.domain.UserEntity;
import io.github.herrcht.identity.repository.UserRepository;
import io.github.herrcht.identity.service.CustomUserDetailsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CustomUserDetailsService userDetailsService;

    @Test
    @DisplayName("Should load AuthenticatedUser when email exists")
    void shouldLoadUserByEmail() {
        UUID id = UUID.randomUUID();
        UserEntity entity = UserEntity.builder()
                .id(id)
                .nickname("Imperador")
                .email("imperador@herrcht.io")
                .passwordHash("hashed")
                .build();

        when(userRepository.findByEmail("imperador@herrcht.io")).thenReturn(Optional.of(entity));

        UserDetails result = userDetailsService.loadUserByUsername("  IMPERADOR@herrcht.io ");

        assertNotNull(result);
        assertInstanceOf(AuthenticatedUser.class, result);
        AuthenticatedUser authUser = (AuthenticatedUser) result;
        assertEquals(id, authUser.getId());
        assertEquals("Imperador", authUser.getNickname());
        assertEquals("imperador@herrcht.io", authUser.getEmail());
        assertEquals("imperador@herrcht.io", authUser.getUsername());
        assertEquals("hashed", authUser.getPassword());
    }

    @Test
    @DisplayName("Should throw UsernameNotFoundException when email does not exist")
    void shouldThrowExceptionWhenUserNotFound() {
        when(userRepository.findByEmail("ghost@herrcht.io")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class,
                () -> userDetailsService.loadUserByUsername("ghost@herrcht.io"));
    }
}