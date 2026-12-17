package io.github.herrcht.iam.web;

import io.github.herrcht.iam.domain.User;
import io.github.herrcht.iam.repository.AccountSecurityTokenRepository;
import io.github.herrcht.iam.repository.UserRepository;
import io.github.herrcht.iam.web.dto.ConfirmEmailRequest;
import io.github.herrcht.iam.web.dto.LoginRequest;
import io.github.herrcht.iam.web.dto.RegisterRequest;
import io.github.herrcht.iam.web.dto.UnlinkEmailRequest;
import io.github.herrcht.iam.web.dto.UpdateEmailRequest;
import io.github.herrcht.mail.EnqueueEmailCommand;
import io.github.herrcht.mail.MailDeliveryGateway;
import io.github.herrcht.mail.MailOutboxService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "herrcht.mail.outbox.enabled=false",
        "herrcht.security.account-tokens.verification-resend-cooldown-seconds=60",
        "herrcht.security.account-tokens.max-code-attempts=3"
})
class AccountEmailLifecycleIntegrationTest {

    private static final String PASSWORD = "StrongPassword123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountSecurityTokenRepository tokenRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private MailDeliveryGateway mailDeliveryGateway;

    @MockitoSpyBean
    private MailOutboxService mailOutboxService;

    @BeforeEach
    @AfterEach
    void cleanup() {
        jdbcTemplate.update("DELETE FROM SPRING_SESSION");
        tokenRepository.deleteAll();
        userRepository.deleteAll();
        reset(mailDeliveryGateway, mailOutboxService);
        when(mailDeliveryGateway.isMailEnabled()).thenReturn(true);
    }

    @Test
    @DisplayName("Should execute full email lifecycle: register verification, weak-link claim, change with revert HTML page, and unlink")
    void shouldExecuteFullEmailLifecycleWithRevertAndClaim() throws Exception {
        // 1. Registro com e-mail dispara código de verificação inicial (vínculo fraco)
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("VanguardOne", "pilot@herrcht.io", PASSWORD, "pt-BR")
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email", is("pilot@herrcht.io")))
                .andExpect(jsonPath("$.emailVerified", is(false)));

        ArgumentCaptor<EnqueueEmailCommand> commandCaptor = ArgumentCaptor.forClass(EnqueueEmailCommand.class);
        verify(mailOutboxService, times(1)).enqueue(commandCaptor.capture());
        EnqueueEmailCommand initialCmd = commandCaptor.getValue();
        assertEquals("pilot@herrcht.io", initialCmd.recipientEmail());
        assertEquals("verify-email", initialCmd.templateKey());
        String firstCode = String.valueOf(initialCmd.variables().get("code"));
        assertTrue(firstCode.matches("^\\d{6}$"));

        String tokenOne = loginAndGetToken("VanguardOne");

        // 2. Reenvio imediato bloqueado por cooldown (429 Too Many Requests)
        mockMvc.perform(post("/api/auth/me/email/resend")
                        .header("X-Auth-Token", tokenOne))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code", is("RESEND_COOLDOWN_ACTIVE")));

        // 3. Reivindicação (Claim) de vínculo fraco: outra conta registra com o mesmo e-mail não verificado
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("VanguardTwo", "pilot@herrcht.io", PASSWORD, "en")
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email", is("pilot@herrcht.io")))
                .andExpect(jsonPath("$.emailVerified", is(false)));

        // VanguardOne perdeu o vínculo fraco automaticamente
        User vanguardOneAfterClaim = userRepository.findByNicknameIgnoreCase("VanguardOne").orElseThrow();
        assertNull(vanguardOneAfterClaim.getEmail());
        assertFalse(vanguardOneAfterClaim.isEmailVerified());

        // VanguardTwo confirma o código e estabelece vínculo forte
        verify(mailOutboxService, times(2)).enqueue(commandCaptor.capture());
        String secondCode = String.valueOf(commandCaptor.getValue().variables().get("code"));
        String tokenTwo = loginAndGetToken("VanguardTwo");

        mockMvc.perform(post("/api/auth/me/email/confirm")
                        .header("X-Auth-Token", tokenTwo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ConfirmEmailRequest(secondCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("pilot@herrcht.io")))
                .andExpect(jsonPath("$.emailVerified", is(true)));

        // 4. Unicidade Forte: VanguardOne NÃO pode reivindicar um e-mail já verificado (409 Conflict)
        mockMvc.perform(put("/api/auth/me/email")
                        .header("X-Auth-Token", tokenOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateEmailRequest("pilot@herrcht.io", null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("EMAIL_ALREADY_IN_USE")));

        // 5. Troca de e-mail verificado (VanguardTwo -> newpilot@herrcht.io):
        //    - exige senha atual
        //    - mantém pilot@herrcht.io ativo até confirmar o novo
        mockMvc.perform(put("/api/auth/me/email")
                        .header("X-Auth-Token", tokenTwo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateEmailRequest("newpilot@herrcht.io", "WrongPassword123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is("INVALID_CREDENTIALS")));

        mockMvc.perform(put("/api/auth/me/email")
                        .header("X-Auth-Token", tokenTwo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateEmailRequest("newpilot@herrcht.io", PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("pilot@herrcht.io")))
                .andExpect(jsonPath("$.emailVerified", is(true)))
                .andExpect(jsonPath("$.verificationSent", is(true)));

        verify(mailOutboxService, times(3)).enqueue(commandCaptor.capture());
        String changeCode = String.valueOf(commandCaptor.getValue().variables().get("code"));

        // Confirma o novo e-mail -> dispara aviso com link/token de reversão para pilot@herrcht.io
        mockMvc.perform(post("/api/auth/me/email/confirm")
                        .header("X-Auth-Token", tokenTwo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ConfirmEmailRequest(changeCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("newpilot@herrcht.io")))
                .andExpect(jsonPath("$.emailVerified", is(true)));

        verify(mailOutboxService, times(4)).enqueue(commandCaptor.capture());
        EnqueueEmailCommand revertNoticeCmd = commandCaptor.getValue();
        assertEquals("pilot@herrcht.io", revertNoticeCmd.recipientEmail());
        assertEquals("email-changed-notice", revertNoticeCmd.templateKey());
        String revertToken = String.valueOf(revertNoticeCmd.variables().get("revertToken"));
        assertNotNull(revertToken);

        // 6. Fluxo da Página HTML de Reversão:
        //    - GET exibe tela de visualização sem consumir o token
        mockMvc.perform(get("/api/auth/email/revert")
                        .param("token", revertToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("newpilot@herrcht.io")))
                .andExpect(content().string(containsString("pilot@herrcht.io")))
                .andExpect(content().string(containsString("<form method=\"POST\" action=\"/api/auth/email/revert\">")));

        //    - POST confirma a reversão, exibe tela OK, restaura pilot@herrcht.io e derruba sessões ativas
        mockMvc.perform(post("/api/auth/email/revert")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("token", revertToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("OK")));

        // Sessão antiga de VanguardTwo foi invalidada pela reversão
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", tokenTwo))
                .andExpect(status().isUnauthorized());

        // Reabrir o link de reversão retorna 410 Gone
        mockMvc.perform(get("/api/auth/email/revert")
                        .param("token", revertToken))
                .andExpect(status().isGone());

        // 7. Novo login e desvinculação de e-mail verificado (exige senha)
        String freshTokenTwo = loginAndGetToken("VanguardTwo");
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", freshTokenTwo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("pilot@herrcht.io")))
                .andExpect(jsonPath("$.emailVerified", is(true)));

        mockMvc.perform(delete("/api/auth/me/email")
                        .header("X-Auth-Token", freshTokenTwo))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/auth/me/email")
                        .header("X-Auth-Token", freshTokenTwo)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UnlinkEmailRequest(PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", nullValue()))
                .andExpect(jsonPath("$.emailVerified", is(false)));

        // 8. Desvinculação de e-mail verificado também dispara aviso com link de reversão
        verify(mailOutboxService, times(5)).enqueue(commandCaptor.capture());
        EnqueueEmailCommand unlinkRevertCmd = commandCaptor.getValue();
        assertEquals("pilot@herrcht.io", unlinkRevertCmd.recipientEmail());
        assertEquals("email-unlinked-notice", unlinkRevertCmd.templateKey());
        String unlinkRevertToken = String.valueOf(unlinkRevertCmd.variables().get("revertToken"));
        assertNotNull(unlinkRevertToken);

        mockMvc.perform(get("/api/auth/email/revert")
                        .param("token", unlinkRevertToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("pilot@herrcht.io")))
                .andExpect(content().string(containsString("(unlinked)")));

        mockMvc.perform(post("/api/auth/email/revert")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("token", unlinkRevertToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("OK")));

        // Sessão antiga invalidada e e-mail restaurado como verificado
        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", freshTokenTwo))
                .andExpect(status().isUnauthorized());

        User restoredAfterUnlink = userRepository.findByNicknameIgnoreCase("VanguardTwo").orElseThrow();
        assertEquals("pilot@herrcht.io", restoredAfterUnlink.getEmail());
        assertTrue(restoredAfterUnlink.isEmailVerified());

    }

    @Test
    @DisplayName("Should allow immediate unlinking without password when email is unverified (weak link) and block brute-force attempts")
    void shouldUnlinkWeakEmailWithoutPasswordAndEnforceMaxAttempts() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("ScoutAlpha", "scout@herrcht.io", PASSWORD, "en")
                        )))
                .andExpect(status().isCreated());

        String sessionToken = loginAndGetToken("ScoutAlpha");

        // 3 tentativas erradas esgotam o código (max-code-attempts=3)
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/auth/me/email/confirm")
                            .header("X-Auth-Token", sessionToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new ConfirmEmailRequest("000000"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code", is("INVALID_SECURITY_TOKEN")));
        }

        // Como o token foi invalidado ao atingir o limite, próxima tentativa acusa ausência de verificação pendente
        mockMvc.perform(post("/api/auth/me/email/confirm")
                        .header("X-Auth-Token", sessionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ConfirmEmailRequest("000000"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("NO_PENDING_EMAIL_VERIFICATION")));

        // Vincula outro e-mail não verificado e desvincula imediatamente sem senha
        mockMvc.perform(put("/api/auth/me/email")
                        .header("X-Auth-Token", sessionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateEmailRequest("scout2@herrcht.io", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("scout2@herrcht.io")))
                .andExpect(jsonPath("$.emailVerified", is(false)));

        mockMvc.perform(delete("/api/auth/me/email")
                        .header("X-Auth-Token", sessionToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", nullValue()))
                .andExpect(jsonPath("$.emailVerified", is(false)));
    }

    private String loginAndGetToken(String nickname) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(nickname, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();

        String token = result.getResponse().getHeader("X-Auth-Token");
        assertNotNull(token);
        assertFalse(token.isBlank());
        return token;
    }
}