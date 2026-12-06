package io.github.herrcht.identity.web;

import io.github.herrcht.identity.AuthenticatedUser;
import io.github.herrcht.identity.UserEntity;
import io.github.herrcht.identity.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private SecurityContextRepository securityContextRepository;

    @InjectMocks
    private AuthController authController;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Deve registrar usuário com sucesso normalizando espaços e e-mail")
    void shouldRegisterUserSuccessfully() {
        var request = new AuthController.RegisterRequest("  player1  ", "secret123", "  PLAYER1@Example.COM ");
        UUID generatedId = UUID.randomUUID();

        when(userRepository.existsByUsername("  player1  ")).thenReturn(false);
        when(userRepository.existsByEmail("player1@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hashed");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            u.setId(generatedId);
            return u;
        });

        ResponseEntity<AuthController.AuthUserResponse> response = authController.register(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(generatedId, response.getBody().id());
        assertEquals("player1", response.getBody().username());

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        assertEquals("player1@example.com", captor.getValue().getEmail());
        assertEquals("$2a$hashed", captor.getValue().getPasswordHash());
    }

    @Test
    @DisplayName("Deve registrar usuário sem e-mail quando e-mail for nulo ou em branco")
    void shouldRegisterUserWithoutEmail() {
        var request = new AuthController.RegisterRequest("player2", "secret123", "   ");
        UUID generatedId = UUID.randomUUID();

        when(userRepository.existsByUsername("player2")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hashed");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> {
            UserEntity u = inv.getArgument(0);
            u.setId(generatedId);
            return u;
        });

        ResponseEntity<AuthController.AuthUserResponse> response = authController.register(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        verify(userRepository, never()).existsByEmail(any());
    }

    @Test
    @DisplayName("Deve retornar 409 Conflict quando username já estiver em uso")
    void shouldReturnConflictWhenUsernameExists() {
        var request = new AuthController.RegisterRequest("player1", "secret123", null);
        when(userRepository.existsByUsername("player1")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> authController.register(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve retornar 409 Conflict quando e-mail já estiver em uso")
    void shouldReturnConflictWhenEmailExists() {
        var request = new AuthController.RegisterRequest("player1", "secret123", "dup@example.com");
        when(userRepository.existsByUsername("player1")).thenReturn(false);
        when(userRepository.existsByEmail("dup@example.com")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> authController.register(request));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve autenticar usuário e salvar SecurityContext na sessão")
    void shouldLoginAndSaveSessionContext() {
        var request = new AuthController.LoginRequest("player1", "secret123");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpServletResponse httpResponse = mock(HttpServletResponse.class);

        UUID userId = UUID.randomUUID();
        AuthenticatedUser principal = new AuthenticatedUser(
                UserEntity.builder().id(userId).username("player1").passwordHash("hash").enabled(true).build()
        );
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);

        ResponseEntity<AuthController.AuthUserResponse> response = authController.login(request, httpRequest, httpResponse);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(userId, response.getBody().id());
        assertEquals("player1", response.getBody().username());

        verify(securityContextRepository).saveContext(any(SecurityContext.class), eq(httpRequest), eq(httpResponse));
    }

    @Test
    @DisplayName("Deve propagar BadCredentialsException quando credenciais forem inválidas")
    void shouldPropagateBadCredentialsOnLogin() {
        var request = new AuthController.LoginRequest("player1", "wrong");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpServletResponse httpResponse = mock(HttpServletResponse.class);

        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Credenciais inválidas"));

        assertThrows(BadCredentialsException.class,
                () -> authController.login(request, httpRequest, httpResponse));

        verify(securityContextRepository, never()).saveContext(any(), any(), any());
    }

    @Test
    @DisplayName("Deve invalidar sessão existente no logout")
    void shouldInvalidateSessionOnLogout() {
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpSession session = mock(HttpSession.class);
        when(httpRequest.getSession(false)).thenReturn(session);

        ResponseEntity<Void> response = authController.logout(httpRequest);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(session).invalidate();
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}