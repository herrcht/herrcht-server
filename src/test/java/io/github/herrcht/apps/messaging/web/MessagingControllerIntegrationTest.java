package io.github.herrcht.apps.messaging.web;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.messaging.repository.MessageRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadParticipantRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadRepository;
import io.github.herrcht.apps.moderation.domain.ModerationSanction;
import io.github.herrcht.apps.moderation.domain.SanctionType;
import io.github.herrcht.apps.moderation.repository.ModerationSanctionRepository;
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

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
    private ModerationSanctionRepository sanctionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanup() {
        messageRepository.deleteAll();
        participantRepository.deleteAll();
        threadRepository.deleteAll();
        sanctionRepository.deleteAll();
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
                  "nickname": "%s",
                  "password": "%s"
                }
                """.formatted(nickname, password);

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

        User modUser = userRepository.findByNicknameIgnoreCase(nickname).orElseThrow();
        modUser.setRole(modRole);
        userRepository.save(modUser);

        String loginPayload = """
                {
                  "nickname": "%s",
                  "password": "%s"
                }
                """.formatted(nickname, password);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andReturn();

        return loginResult.getResponse().getHeader("X-Auth-Token");
    }

    private UUID createSanctionForNickname(
            String targetNickname,
            String moderatorNickname,
            SanctionType type,
            Integer durationMinutes,
            String reason
    ) {
        User target = userRepository.findByNicknameIgnoreCase(targetNickname).orElseThrow();
        User moderator = userRepository.findByNicknameIgnoreCase(moderatorNickname).orElseThrow();
        Instant now = Instant.now();
        Instant expiresAt = durationMinutes != null ? now.plusSeconds(durationMinutes * 60L) : null;

        ModerationSanction sanction = sanctionRepository.save(new ModerationSanction(
                UUID.randomUUID(),
                target.getId(),
                moderator.getId(),
                type,
                reason,
                null,
                null,
                expiresAt,
                now
        ));
        return sanction.getId();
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

        UUID sanctionId = createSanctionForNickname(
                "SanctionedPlayer",
                "ModGuardian",
                SanctionType.CHAT_MUTE,
                60,
                "Spamming global chat"
        );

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

        // Mesmo com CHAT_MUTE ativo, o jogador consegue abrir a apelação
        MvcResult appealResult = mockMvc.perform(post("/api/messages/appeals")
                        .header("X-Auth-Token", playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(appealPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channelType").value("MODERATION_APPEAL"))
                .andExpect(jsonPath("$.referenceId").value(sanctionId.toString()))
                .andReturn();

        String threadId = objectMapper.readTree(appealResult.getResponse().getContentAsString()).get("id").asText();

        // Verifica se a sanção agora aponta para o appealThreadId criado
        mockMvc.perform(get("/api/moderation/sanctions/me")
                        .header("X-Auth-Token", playerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(sanctionId.toString()))
                .andExpect(jsonPath("$.content[0].appealThreadId").value(threadId));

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

    @Test
    @DisplayName("Should reject appeal when sanction does not exist or belongs to another player")
    void shouldRejectAppealForNonExistentOrUnownedSanction() throws Exception {
        String victimToken = registerAndLogin("victim@herrcht.test", "VictimPlayer", "StrongPass123!");
        String intruderToken = registerAndLogin("intruder@herrcht.test", "IntruderPlayer", "StrongPass123!");
        createStaffUserAndLogin("mod2@herrcht.test", "ModGuardian2", "StrongPass123!");

        // 1. Tentativa com sanctionId inexistente
        String nonExistentPayload = """
                {
                  "sanctionId": "%s",
                  "subject": "Ghost sanction",
                  "body": "Trying to appeal a random UUID."
                }
                """.formatted(UUID.randomUUID());

        mockMvc.perform(post("/api/messages/appeals")
                        .header("X-Auth-Token", victimToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nonExistentPayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MESSAGE_THREAD_ACCESS_DENIED"));

        // 2. Sanção pertence apenas a VictimPlayer
        UUID victimSanctionId = createSanctionForNickname(
                "VictimPlayer",
                "ModGuardian2",
                SanctionType.WARNING,
                null,
                "Off-topic behavior"
        );

        // 3. IntruderPlayer tenta abrir apelação usando a sanção de VictimPlayer (IDOR)
        String idorPayload = """
                {
                  "sanctionId": "%s",
                  "subject": "Appealing someone else sanction",
                  "body": "Should be denied."
                }
                """.formatted(victimSanctionId);

        mockMvc.perform(post("/api/messages/appeals")
                        .header("X-Auth-Token", intruderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(idorPayload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MESSAGE_THREAD_ACCESS_DENIED"));
    }

    @Test
    @DisplayName("Should reuse existing appeal thread instead of creating duplicates for the same sanction")
    void shouldReuseExistingAppealThreadPerSanction() throws Exception {
        String playerToken = registerAndLogin("dedup@herrcht.test", "DedupPlayer", "StrongPass123!");
        String modToken = createStaffUserAndLogin("mod3@herrcht.test", "ModGuardian3", "StrongPass123!");

        UUID sanctionId = createSanctionForNickname(
                "DedupPlayer",
                "ModGuardian3",
                SanctionType.WARNING,
                null,
                "Rule violation test"
        );

        // Primeira chamada cria a thread de apelação
        MvcResult firstAppeal = mockMvc.perform(post("/api/messages/appeals")
                        .header("X-Auth-Token", playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sanctionId": "%s",
                                  "subject": "First appeal",
                                  "body": "Initial explanation."
                                }
                                """.formatted(sanctionId)))
                .andExpect(status().isCreated())
                .andReturn();

        String firstThreadId = objectMapper.readTree(firstAppeal.getResponse().getContentAsString())
                .get("id")
                .asText();

        // Segunda chamada para a mesma sanção deve anexar mensagem na mesma thread (sem duplicar)
        mockMvc.perform(post("/api/messages/appeals")
                        .header("X-Auth-Token", playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sanctionId": "%s",
                                  "subject": "Duplicate attempt",
                                  "body": "Additional details for the same sanction."
                                }
                                """.formatted(sanctionId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(firstThreadId))
                .andExpect(jsonPath("$.messages", hasSize(2)));

        // Confirma na visão da moderação que existe apenas 1 thread aberta
        mockMvc.perform(get("/api/moderation/appeals")
                        .header("X-Auth-Token", modToken)
                        .param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(firstThreadId));

        // Fecha a thread e valida que uma terceira tentativa via /api/messages/appeals também é barrada
        mockMvc.perform(post("/api/moderation/appeals/{threadId}/close", firstThreadId)
                        .header("X-Auth-Token", modToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/messages/appeals")
                        .header("X-Auth-Token", playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sanctionId": "%s",
                                  "subject": "Reopen attempt",
                                  "body": "Trying after closure."
                                }
                                """.formatted(sanctionId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MESSAGE_THREAD_CLOSED"));
    }
}