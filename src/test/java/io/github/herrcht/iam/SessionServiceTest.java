package io.github.herrcht.iam;

import io.github.herrcht.iam.exception.SessionNotFoundException;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.MapSession;
import org.springframework.session.Session;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    private ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepositoryProvider;

    @Mock
    private FindByIndexNameSessionRepository<MapSession> sessionRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private SessionService sessionService;

    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() {
        lenient().when(sessionRepositoryProvider.getIfAvailable())
                .thenReturn((FindByIndexNameSessionRepository) sessionRepository);
    }

    @Test
    @DisplayName("Should list own active sessions marking current session")
    void shouldListOwnSessions() {
        UUID userId = UUID.randomUUID();
        MapSession current = new MapSession("sess-1");
        current.setLastAccessedTime(Instant.now());

        MapSession older = new MapSession("sess-2");
        older.setLastAccessedTime(Instant.now().minusSeconds(600));

        when(sessionRepository.findByPrincipalName(userId.toString()))
                .thenReturn(Map.of("sess-1", current, "sess-2", older));

        var list = sessionService.listOwnSessions(userId, "sess-1");

        assertEquals(2, list.size());
        assertEquals("sess-1", list.get(0).sessionId());
        assertTrue(list.get(0).current());
        assertEquals("sess-2", list.get(1).sessionId());
        assertFalse(list.get(1).current());
    }

    @Test
    @DisplayName("Should throw SessionNotFoundException when revoking session owned by another user")
    void shouldForbidRevokingForeignSession() {
        UUID userId = UUID.randomUUID();
        when(sessionRepository.findByPrincipalName(userId.toString()))
                .thenReturn(Map.of("sess-1", new MapSession("sess-1")));

        assertThrows(SessionNotFoundException.class,
                () -> sessionService.revokeOwnSession(userId, "foreign-sess"));
        verify(sessionRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("Should revoke all other own sessions preserving current session")
    void shouldRevokeAllOtherOwnSessions() {
        UUID userId = UUID.randomUUID();
        when(sessionRepository.findByPrincipalName(userId.toString()))
                .thenReturn(Map.of(
                        "sess-current", new MapSession("sess-current"),
                        "sess-mobile", new MapSession("sess-mobile"),
                        "sess-old-web", new MapSession("sess-old-web")
                ));

        int revoked = sessionService.revokeAllOtherOwnSessions(userId, "sess-current");

        assertEquals(2, revoked);
        verify(sessionRepository).deleteById("sess-mobile");
        verify(sessionRepository).deleteById("sess-old-web");
        verify(sessionRepository, never()).deleteById("sess-current");
    }
}