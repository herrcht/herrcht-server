package io.github.herrcht.iam.web;

import io.github.herrcht.iam.AuthenticatedUser;
import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.exception.InvalidCredentialsException;
import io.github.herrcht.iam.service.AuthService;
import io.github.herrcht.iam.service.SessionService;
import io.github.herrcht.iam.service.UserService;
import io.github.herrcht.iam.web.dto.AuthUserResponse;
import io.github.herrcht.iam.web.dto.LoginRequest;
import io.github.herrcht.iam.web.dto.RegisterRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private UserService userService;

    @Mock
    private SessionService sessionService;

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
    @DisplayName("Should return 201 Created on registration")
    void shouldRegisterUser() {
        var request = new RegisterRequest("Imperador", "imp@herrcht.io", "secret123");
        var expected = new AuthUserResponse(UUID.randomUUID(), "Imperador", "imp@herrcht.io");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(authService.register(request)).thenReturn(expected);

        ResponseEntity<AuthUserResponse> response = authController.register(request, httpRequest);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(expected, response.getBody());
        verify(httpRequest).getHeader("X-Forwarded-For");
    }

    @Test
    @DisplayName("Should authenticate user and save SecurityContext in session")
    void shouldLoginAndSaveSessionContext() {
        var request = new LoginRequest("IMP@Herrcht.IO", "secret123");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpServletResponse httpResponse = mock(HttpServletResponse.class);
        when(httpRequest.getHeader("X-Forwarded-For")).thenReturn("203.0.113.10, 10.0.0.1");

        UUID userId = UUID.randomUUID();
        AuthenticatedUser principal = new AuthenticatedUser(
                User.builder()
                        .id(userId)
                        .nickname("Imperador")
                        .email("imp@herrcht.io")
                        .passwordHash("hash")
                        .build()
        );
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);

        ResponseEntity<AuthUserResponse> response = authController.login(request, httpRequest, httpResponse);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(userId, response.getBody().id());
        assertEquals("Imperador", response.getBody().nickname());
        assertEquals("imp@herrcht.io", response.getBody().email());

        verify(securityContextRepository).saveContext(any(SecurityContext.class), eq(httpRequest), eq(httpResponse));
    }

    @Test
    @DisplayName("Should throw InvalidCredentialsException when authentication fails")
    void shouldThrowInvalidCredentialsOnLoginFailure() {
        var request = new LoginRequest("imp@herrcht.io", "wrong");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpServletResponse httpResponse = mock(HttpServletResponse.class);
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");

        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(InvalidCredentialsException.class,
                () -> authController.login(request, httpRequest, httpResponse));

        verify(securityContextRepository, never()).saveContext(any(), any(), any());
    }

    @Test
    @DisplayName("Should invalidate existing session on logout")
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