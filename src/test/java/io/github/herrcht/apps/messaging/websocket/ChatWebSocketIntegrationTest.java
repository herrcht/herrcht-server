package io.github.herrcht.apps.messaging.websocket;

import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.messaging.web.dto.ChatMessageRequest;
import io.github.herrcht.apps.messaging.web.dto.ThreadResponse.EphemeralChatDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatWebSocketIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final RestClient restClient = RestClient.create();

    @AfterEach
    void cleanup() {
        userRepository.deleteAll();
        roleRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM SPRING_SESSION_ATTRIBUTES");
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
    }

    private String registerAndLogin(String email, String nickname, String password) {
        String baseUrl = "http://localhost:" + port;
        restClient.post()
                .uri(baseUrl + "/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", email, "nickname", nickname, "password", password))
                .retrieve()
                .toBodilessEntity();

        ResponseEntity<Void> loginResponse = restClient.post()
                .uri(baseUrl + "/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("nickname", nickname, "password", password))
                .retrieve()
                .toBodilessEntity();

        return loginResponse.getHeaders().getFirst("X-Auth-Token");
    }

    private WebSocketStompClient createStompClient() {
        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new JacksonJsonMessageConverter());
        return stompClient;
    }

    @Test
    @DisplayName("Should broadcast ephemeral chat messages to online subscribers in GLOBAL channel")
    void shouldBroadcastEphemeralMessageInGlobalChannel() throws Exception {
        String senderToken = registerAndLogin("ws1@herrcht.test", "StarLord", "StrongPass123!");
        String listenerToken = registerAndLogin("ws2@herrcht.test", "NovaPilot", "StrongPass123!");

        String wsUrl = "ws://localhost:" + port + "/ws/chat";

        WebSocketHttpHeaders listenerHeaders = new WebSocketHttpHeaders();
        listenerHeaders.add("X-Auth-Token", listenerToken);

        WebSocketHttpHeaders senderHeaders = new WebSocketHttpHeaders();
        senderHeaders.add("X-Auth-Token", senderToken);

        WebSocketStompClient listenerClient = createStompClient();
        WebSocketStompClient senderClient = createStompClient();

        BlockingQueue<EphemeralChatDto> receivedMessages = new LinkedBlockingQueue<>();

        StompSession listenerSession = listenerClient
                .connectAsync(wsUrl, listenerHeaders, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);

        listenerSession.subscribe("/topic/chat.GLOBAL", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return EphemeralChatDto.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                if (payload instanceof EphemeralChatDto dto) {
                    receivedMessages.offer(dto);
                }
            }
        });

        StompSession senderSession = senderClient
                .connectAsync(wsUrl, senderHeaders, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);

        Thread.sleep(150);

        senderSession.send("/app/chat.GLOBAL", new ChatMessageRequest("Greetings from orbit!"));

        EphemeralChatDto received = receivedMessages.poll(5, TimeUnit.SECONDS);
        assertNotNull(received, "Expected listener to receive broadcast message");
        assertEquals("GLOBAL", received.channel());
        assertEquals("StarLord", received.senderNickname());
        assertEquals("Greetings from orbit!", received.content());
        assertFalse(received.staff());

        listenerSession.disconnect();
        senderSession.disconnect();
    }
}