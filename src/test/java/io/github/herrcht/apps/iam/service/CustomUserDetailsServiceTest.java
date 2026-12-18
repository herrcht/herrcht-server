package io.github.herrcht.apps.iam.service;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.UserRepository;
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
    @DisplayName("Should load AuthenticatedUser when nickname exists")
    void shouldLoadUserByNickname() {
        UUID id = UUID.randomUUID();
        User entity = User.builder()
                .id(id)
                .nickname("Imperador")
                .email("imperador@herrcht.io")
                .emailVerified(true)
                .passwordHash("hashed")
                .build();

        when(userRepository.findByNicknameIgnoreCase("IMPERADOR")).thenReturn(Optional.of(entity));

        UserDetails result = userDetailsService.loadUserByUsername("  IMPERADOR ");

        assertNotNull(result);
        assertInstanceOf(AuthenticatedUser.class, result);
        AuthenticatedUser authUser = (AuthenticatedUser) result;
        assertEquals(id, authUser.getId());
        assertEquals("Imperador", authUser.getNickname());
        assertEquals("imperador@herrcht.io", authUser.getEmail());
        assertTrue(authUser.isEmailVerified());
        assertEquals(id.toString(), authUser.getUsername());
        assertEquals("hashed", authUser.getPassword());
    }

    @Test
    @DisplayName("Should load AuthenticatedUser when account has no email")
    void shouldLoadUserWithoutEmail() {
        UUID id = UUID.randomUUID();
        User entity = User.builder()
                .id(id)
                .nickname("Nomade")
                .email(null)
                .emailVerified(false)
                .passwordHash("hashed")
                .build();

        when(userRepository.findByNicknameIgnoreCase("Nomade")).thenReturn(Optional.of(entity));

        UserDetails result = userDetailsService.loadUserByUsername("Nomade");

        assertNotNull(result);
        AuthenticatedUser authUser = (AuthenticatedUser) result;
        assertEquals(id, authUser.getId());
        assertEquals("Nomade", authUser.getNickname());
        assertNull(authUser.getEmail());
        assertFalse(authUser.isEmailVerified());
        assertEquals(id.toString(), authUser.getUsername());
    }

    @Test
    @DisplayName("Should throw UsernameNotFoundException when nickname does not exist")
    void shouldThrowExceptionWhenUserNotFound() {
        when(userRepository.findByNicknameIgnoreCase("GhostPlayer")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class,
                () -> userDetailsService.loadUserByUsername("GhostPlayer"));
    }
}