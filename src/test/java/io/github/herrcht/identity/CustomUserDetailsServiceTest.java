package io.github.herrcht.identity;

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
    @DisplayName("Deve carregar AuthenticatedUser quando o username existir")
    void shouldLoadUserByUsername() {
        UUID id = UUID.randomUUID();
        UserEntity entity = UserEntity.builder()
                .id(id)
                .username("player1")
                .passwordHash("hashed")
                .enabled(true)
                .build();

        when(userRepository.findByUsername("player1")).thenReturn(Optional.of(entity));

        UserDetails result = userDetailsService.loadUserByUsername("player1");

        assertNotNull(result);
        assertInstanceOf(AuthenticatedUser.class, result);
        assertEquals(id, ((AuthenticatedUser) result).getId());
        assertEquals("player1", result.getUsername());
        assertEquals("hashed", result.getPassword());
        assertTrue(result.isEnabled());
    }

    @Test
    @DisplayName("Deve lançar UsernameNotFoundException quando usuário não existir")
    void shouldThrowExceptionWhenUserNotFound() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class,
                () -> userDetailsService.loadUserByUsername("ghost"));
    }
}