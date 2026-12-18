package io.github.herrcht.apps.moderation;

import io.github.herrcht.apps.iam.Permission;
import io.github.herrcht.apps.iam.domain.Role;
import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.RoleRepository;
import io.github.herrcht.apps.iam.repository.UserNicknameHistoryRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.messaging.repository.MessageRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadParticipantRepository;
import io.github.herrcht.apps.messaging.repository.MessageThreadRepository;
import io.github.herrcht.apps.moderation.repository.ModerationReportRepository;
import io.github.herrcht.apps.moderation.repository.ModerationSanctionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.Set;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModerationAndBroadcastIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserNicknameHistoryRepository nicknameHistoryRepository;
    @Autowired private ModerationSanctionRepository sanctionRepository;
    @Autowired private ModerationReportRepository reportRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private MessageThreadParticipantRepository participantRepository;
    @Autowired private MessageThreadRepository threadRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanup();
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    private void cleanup() {
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
        sanctionRepository.deleteAll();
        reportRepository.deleteAll();
        messageRepository.deleteAll();
        participantRepository.deleteAll();
        threadRepository.deleteAll();
        nicknameHistoryRepository.deleteAll();
        userRepository.deleteAll();
        roleRepository.findAll().stream()
                .filter(r -> !r.isSystem())
                .forEach(roleRepository::delete);
    }

    private String loginAndGetToken(String nickname, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"%s","password":"%s"}
                                """.formatted(nickname, password)))
                .andExpect(status().isOk())
                .andReturn();
        return res.getResponse().getHeader("X-Auth-Token");
    }

    @Test
    @DisplayName("Should execute full moderation workflow: report, warning + SYSTEM message, mute enforcement, ban + session revocation, and staff broadcast")
    void shouldExecuteFullModerationAndBroadcastWorkflow() throws Exception {
        Role modRole = roleRepository.findByCode("MODERATOR").orElseGet(() ->
                roleRepository.save(Role.builder()
                        .code("MODERATOR")
                        .name("Moderator")
                        .priority(50)
                        .system(true)
                        .permissions(Set.of(Permission.ROLE_MODERATOR))
                        .build())
        );

        userRepository.save(User.builder()
                .nickname("StaffMod")
                .email("mod@herrcht.io")
                .passwordHash(passwordEncoder.encode("StrongPass123!"))
                .role(modRole)
                .build());

        userRepository.save(User.builder()
                .nickname("ReporterPilot")
                .email("reporter@herrcht.io")
                .passwordHash(passwordEncoder.encode("StrongPass123!"))
                .build());

        userRepository.save(User.builder()
                .nickname("ToxicPilot")
                .email("toxic@herrcht.io")
                .passwordHash(passwordEncoder.encode("StrongPass123!"))
                .build());

        String modToken = loginAndGetToken("StaffMod", "StrongPass123!");
        String reporterToken = loginAndGetToken("ReporterPilot", "StrongPass123!");
        String toxicToken = loginAndGetToken("ToxicPilot", "StrongPass123!");

        // 1. Jogador comum não pode acessar endpoints de staff (403)
        mockMvc.perform(get("/api/moderation/staff/reports")
                        .header("X-Auth-Token", reporterToken))
                .andExpect(status().isForbidden());

        // 2. Jogador abre denúncia contra ToxicPilot
        MvcResult reportRes = mockMvc.perform(post("/api/moderation/reports")
                        .header("X-Auth-Token", reporterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetNickname": "ToxicPilot",
                                  "category": "HARASSMENT",
                                  "sourceType": "CHAT_MESSAGE",
                                  "description": "Repeated personal insults in global chat channel."
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        String reportId = objectMapper.readTree(reportRes.getResponse().getContentAsString()).get("id").asText();

        // 3. Moderador emite CHAT_MUTE vinculado à denúncia -> resolve denúncia e dispara SYSTEM notification
        mockMvc.perform(post("/api/moderation/staff/sanctions")
                        .header("X-Auth-Token", modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetNickname": "ToxicPilot",
                                  "type": "CHAT_MUTE",
                                  "durationMinutes": 60,
                                  "reason": "Harassment in global chat",
                                  "internalNote": "Verified chat logs",
                                  "reportId": "%s"
                                }
                                """.formatted(reportId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("CHAT_MUTE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // 4. ToxicPilot tenta enviar DM enquanto mutado -> bloqueado com USER_MUTED (403)
        mockMvc.perform(post("/api/messages/direct")
                        .header("X-Auth-Token", toxicToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientNickname": "ReporterPilot",
                                  "subject": "Why report me?",
                                  "body": "Trying to bypass mute"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_MUTED"));

        // 5. ToxicPilot recebeu a notificação oficial do sistema na inbox e vê sua sanção
        mockMvc.perform(get("/api/moderation/sanctions/me")
                        .header("X-Auth-Token", toxicToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));

        mockMvc.perform(get("/api/messages/inbox")
                        .header("X-Auth-Token", toxicToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].channelType").value("SYSTEM"));

        // 6. Staff envia Broadcast global para todos os não-staff (ReporterPilot e ToxicPilot = 2)
        mockMvc.perform(post("/api/messages/system/broadcast")
                        .header("X-Auth-Token", modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "subject": "Galaxy Event Starting",
                                  "body": "Sector 9 wormhole opens in 10 minutes!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.targetScope").value("ALL_NON_STAFF"))
                .andExpect(jsonPath("$.deliveredCount").value(2));

        // 7. Moderador bane ToxicPilot -> sessão ativa é invalidada imediatamente e novo login retorna ACCOUNT_BANNED
        mockMvc.perform(post("/api/moderation/staff/sanctions")
                        .header("X-Auth-Token", modToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetNickname": "ToxicPilot",
                                  "type": "TEMPORARY_BAN",
                                  "durationMinutes": 1440,
                                  "reason": "Continued severe misconduct"
                                }
                                """))
                .andExpect(status().isCreated());

        // Sessão antiga invalidada (401)
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", toxicToken))
                .andExpect(status().isUnauthorized());

        // Tentativa de novo login bloqueada com ACCOUNT_BANNED (403)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"ToxicPilot","password":"StrongPass123!"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_BANNED"));
    }

    @Test
    @DisplayName("Should enforce nickname change cooldown and 3-month quarantine on registration and rename")
    void shouldEnforceNicknameHistoryCooldownAndQuarantine() throws Exception {
        userRepository.save(User.builder()
                .nickname("AlphaOne")
                .email("alpha@herrcht.io")
                .passwordHash(passwordEncoder.encode("StrongPass123!"))
                .build());

        String alphaToken = loginAndGetToken("AlphaOne", "StrongPass123!");

        // 1. Troca nickname de AlphaOne para AlphaPrime -> sucesso e AlphaOne entra em quarentena
        mockMvc.perform(patch("/api/auth/me/nickname")
                        .header("X-Auth-Token", alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"AlphaPrime"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("AlphaPrime"))
                .andExpect(jsonPath("$.nextNicknameChangeAt").isNotEmpty());

        // 2. Tenta trocar novamente dentro de 7 dias -> 429 NICKNAME_CHANGE_COOLDOWN
        mockMvc.perform(patch("/api/auth/me/nickname")
                        .header("X-Auth-Token", alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"AlphaSecond"}
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("NICKNAME_CHANGE_COOLDOWN"));

        // 3. Novo jogador tenta registrar usando "AlphaOne" (em quarentena) -> 409 NICKNAME_IN_QUARANTINE
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nickname": "AlphaOne",
                                  "email": "impostor@herrcht.io",
                                  "password": "StrongPass123!"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NICKNAME_IN_QUARANTINE"));

        // 4. Histórico de nicknames visível no /api/auth/me/nickname-history
        mockMvc.perform(get("/api/auth/me/nickname-history")
                        .header("X-Auth-Token", alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].oldNickname").value("AlphaOne"))
                .andExpect(jsonPath("$[0].newNickname").value("AlphaPrime"));
    }
}