package io.github.herrcht.messaging.web;

import io.github.herrcht.iam.Permission;
import io.github.herrcht.iam.domain.Role;
import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.repository.RoleRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.messaging.repository.MessageRepository;
import io.github.herrcht.messaging.repository.MessageThreadParticipantRepository;
import io.github.herrcht.messaging.repository.MessageThreadRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MessagingControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private MessageThreadParticipantRepository participantRepository;

    @Autowired
    private MessageThreadRepository threadRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanup() {
        messageRepository.deleteAll();
        participantRepository.deleteAll();
        threadRepository.deleteAll();
        userRepository.deleteAll();
        roleRepository.findByCode("MODERATOR_TEST").ifPresent(roleRepository::delete);
        jdbcTemplate.update("DELETE FROM SPRING_SESSION_ATTRIBUTES");
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
    }

    private String registerAndLogin(String email, String nickname, String password) throws Exception {
        String registerPayload = """
                {
                  "email": "%s",
                  "nickname": "%s",
                  "password": "%s"
                }
                """.formatted(email, nickname, password);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated());

        String loginPayload = """
                {
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andReturn();

        return loginResult.getResponse().getHeader("X-Auth-Token");
    }

    private String createStaffUserAndLogin(String email, String nickname, String password) throws Exception {
        Role modRole = Role.builder()
                .code("MODERATOR_TEST")
                .name("Moderator Test")
                .description("Test moderator role")
                .system(false)
                .priority(50)
                .permissions(Set.of(Permission.MODERATION_APPEAL_MANAGE, Permission.CHAT_STAFF_ACCESS))
                .build();
        roleRepository.save(modRole);

        // Registra via endpoint oficial e vincula o cargo antes do login
        String registerPayload = """
                {
                  "email": "%s",
                  "nickname": "%s",
                  "password": "%s"
                }
                """.formatted(email, nickname, password);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated());

        User modUser = userRepository.findByEmail(email).orElseThrow();
        modUser.setRole(modRole);
        userRepository.save(modUser);

        String loginPayload = """
                {
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andReturn();

        return loginResult.getResponse().getHeader("X-Auth-Token");
    }

    @Test
    @DisplayName("Should require authentication for messaging endpoints")
    void shouldRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/messages/inbox"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("Should execute full direct message lifecycle between two players")
    void shouldCompleteDirectMessageLifecycle() throws Exception {
        String aliceToken = registerAndLogin("alice@herrcht.test", "Alice", "StrongPass123!");
        String bobToken = registerAndLogin("bob@herrcht.test", "Bob", "StrongPass123!");

        String createBody = """
                {
                  "recipientNickname": "Bob",
                  "subject": "Trade Agreement",
                  "body": "Hello Bob, want to exchange minerals for water?"
                }
                """;

        MvcResult createResult = mockMvc.perform(post("/api/messages/direct")
                        .header("X-Auth-Token", aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channelType").value("DIRECT"))
                .andExpect(jsonPath("$.subject").value("Trade Agreement"))
                .andExpect(jsonPath("$.messages", hasSize(1)))
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String threadId = createdJson.get("id").asText();

        mockMvc.perform(get("/api/messages/unread-count")
                        .header("X-Auth-Token", bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        mockMvc.perform(get("/api/messages/inbox")
                        .header("X-Auth-Token", bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(threadId))
                .andExpect(jsonPath("$.content[0].unread").value(true));

        mockMvc.perform(get("/api/messages/{threadId}", threadId)
                        .header("X-Auth-Token", bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages", hasSize(1)));

        mockMvc.perform(get("/api/messages/unread-count")
                        .header("X-Auth-Token", bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(post("/api/messages/{threadId}/reply", threadId)
                        .header("X-Auth-Token", bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"Deal! Sending freighters now.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages", hasSize(2)));

        mockMvc.perform(get("/api/messages/unread-count")
                        .header("X-Auth-Token", aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        mockMvc.perform(patch("/api/messages/{threadId}/archive", threadId)
                        .header("X-Auth-Token", aliceToken)
                        .param("archived", "true"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/messages/inbox")
                        .header("X-Auth-Token", aliceToken)
                        .param("archived", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));

        mockMvc.perform(delete("/api/messages/{threadId}", threadId)
                        .header("X-Auth-Token", aliceToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/messages/inbox")
                        .header("X-Auth-Token", aliceToken)
                        .param("archived", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    @DisplayName("Should handle moderation appeal creation, moderator reply, and closing")
    void shouldCompleteModerationAppealFlow() throws Exception {
        String playerToken = registerAndLogin("player@herrcht.test", "SanctionedPlayer", "StrongPass123!");
        String modToken = createStaffUserAndLogin("mod@herrcht.test", "ModGuardian", "StrongPass123!");
        UUID sanctionId = UUID.randomUUID();

        mockMvc.perform(get("/api/moderation/appeals")
                        .header("X-Auth-Token", playerToken))
                .andExpect(status().isForbidden());

        String appealPayload = """
                {
                  "sanctionId": "%s",
                  "subject": "Appeal for mute sanction",
                  "body": "I believe my message was misunderstood."
                }
                """.formatted(sanctionId);

        MvcResult appealResult = mockMvc.perform(post("/api/messages/appeals")
                        .header("X-Auth-Token", playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channelType").value("MODERATION_APPEAL"))
                .andExpect(jsonPath("$.referenceId").value(sanctionId.toString()))
                .andReturn();

        String threadId = objectMapper.readTree(appealResult.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/moderation/appeals")
                        .header("X-Auth-Token", modToken)
                        .param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(threadId));

        mockMvc.perform(post("/api/moderation/appeals/{threadId}/reply", threadId)
                        .header("X-Auth-Token", modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"Reviewed. Sanction reduced to warning.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.senderType").value("MODERATOR"))
                .andExpect(jsonPath("$.senderNickname").value("ModGuardian"));

        mockMvc.perform(post("/api/moderation/appeals/{threadId}/close", threadId)
                        .header("X-Auth-Token", modToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/messages/{threadId}/reply", threadId)
                        .header("X-Auth-Token", playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"Thank you!\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MESSAGE_THREAD_CLOSED"));
    }

    @Test
    @DisplayName("Should expose STAFF chat channel only to authorized staff users")
    void shouldFilterChatChannelsByPermission() throws Exception {
        String playerToken = registerAndLogin("pilot@herrcht.test", "PilotOne", "StrongPass123!");
        String modToken = createStaffUserAndLogin("staff@herrcht.test", "StaffOne", "StrongPass123!");

        mockMvc.perform(get("/api/chat/channels")
                        .header("X-Auth-Token", playerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("GLOBAL", "TRADE", "HELP")));

        mockMvc.perform(get("/api/chat/channels")
                        .header("X-Auth-Token", modToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("GLOBAL", "TRADE", "HELP", "STAFF")));
    }
}