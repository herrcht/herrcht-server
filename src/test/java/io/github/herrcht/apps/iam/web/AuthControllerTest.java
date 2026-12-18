package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.AuthenticatedUser;
import io.github.herrcht.apps.iam.exception.AccountBannedException;
import io.github.herrcht.apps.iam.exception.InvalidCredentialsException;
import io.github.herrcht.apps.iam.service.AuthService;
import io.github.herrcht.apps.iam.service.SessionService;
import io.github.herrcht.apps.iam.service.UserService;
import io.github.herrcht.apps.iam.web.dto.AuthUserResponse;
import io.github.herrcht.apps.iam.web.dto.LoginRequest;
import io.github.herrcht.apps.iam.web.dto.RegisterRequest;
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
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private UserService userService;

    @Mock
    private SessionService sessionService;

    @InjectMocks
    private AuthController authController;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should return 201 Created on registration with optional email")
    void shouldRegisterUser() {
        var request = new RegisterRequest("Imperador", "imp@herrcht.io", "secret123", null);
        var expected = new AuthUserResponse(UUID.randomUUID(), "Imperador", "imp@herrcht.io", false, null);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(authService.register(request)).thenReturn(expected);

        ResponseEntity<AuthUserResponse> response = authController.register(request, httpRequest);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(expected, response.getBody());
    }

    @Test
    @DisplayName("Should return 201 Created on registration without email")
    void shouldRegisterUserWithoutEmail() {
        var request = new RegisterRequest("Imperador", null, "secret123", null);
        var expected = new AuthUserResponse(UUID.randomUUID(), "Imperador", null, false, null);
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");
        when(authService.register(request)).thenReturn(expected);

        ResponseEntity<AuthUserResponse> response = authController.register(request, httpRequest);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertNull(response.getBody().email());
        assertFalse(response.getBody().emailVerified());
    }

    @Test
    @DisplayName("Should delegate login by nickname to AuthService and return 200 OK")
    void shouldLoginAndReturnAuthenticatedUser() {
        var request = new LoginRequest("Imperador", "secret123");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpServletResponse httpResponse = mock(HttpServletResponse.class);
        when(httpRequest.getRemoteAddr()).thenReturn("203.0.113.10");

        UUID userId = UUID.randomUUID();
        var expected = new AuthUserResponse(userId, "Imperador", "imp@herrcht.io", true, null);
        when(authService.login(request, httpRequest, httpResponse)).thenReturn(expected);

        ResponseEntity<AuthUserResponse> response = authController.login(request, httpRequest, httpResponse);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(userId, response.getBody().id());
        assertEquals("Imperador", response.getBody().nickname());
        assertEquals("imp@herrcht.io", response.getBody().email());
        assertTrue(response.getBody().emailVerified());

        verify(authService).login(request, httpRequest, httpResponse);
    }

    @Test
    @DisplayName("Should propagate InvalidCredentialsException when login fails")
    void shouldThrowInvalidCredentialsOnLoginFailure() {
        var request = new LoginRequest("Imperador", "wrong");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpServletResponse httpResponse = mock(HttpServletResponse.class);
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");

        when(authService.login(request, httpRequest, httpResponse))
                .thenThrow(new InvalidCredentialsException());

        assertThrows(InvalidCredentialsException.class,
                () -> authController.login(request, httpRequest, httpResponse));
    }

    @Test
    @DisplayName("Should propagate AccountBannedException when user is suspended or banned")
    void shouldThrowAccountBannedWhenUserIsBanned() {
        var request = new LoginRequest("BannedPlayer", "secret123");
        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpServletResponse httpResponse = mock(HttpServletResponse.class);
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");

        when(authService.login(request, httpRequest, httpResponse))
                .thenThrow(new AccountBannedException("Account suspended"));

        assertThrows(AccountBannedException.class,
                () -> authController.login(request, httpRequest, httpResponse));
    }

    @Test
    @DisplayName("Should invalidate existing session on logout")
    void shouldInvalidateSessionOnLogout() {
        AuthenticatedUser user = mock(AuthenticatedUser.class);
        when(user.getId()).thenReturn(UUID.randomUUID());

        HttpServletRequest httpRequest = mock(HttpServletRequest.class);
        HttpSession session = mock(HttpSession.class);
        when(httpRequest.getSession(false)).thenReturn(session);
        when(httpRequest.getRemoteAddr()).thenReturn("127.0.0.1");

        ResponseEntity<Void> response = authController.logout(user, httpRequest);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(session).invalidate();
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}