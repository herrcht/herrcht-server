package io.github.herrcht.apps.iam.web;

import io.github.herrcht.apps.iam.domain.User;
import io.github.herrcht.apps.iam.repository.AccountSecurityTokenRepository;
import io.github.herrcht.apps.iam.repository.UserRepository;
import io.github.herrcht.apps.iam.web.dto.*;
import io.github.herrcht.apps.mail.EnqueueEmailCommand;
import io.github.herrcht.apps.mail.MailDeliveryGateway;
import io.github.herrcht.apps.mail.MailOutboxService;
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

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "herrcht.mail.outbox.enabled=false",
        "herrcht.security.account-tokens.password-resend-cooldown-seconds=60",
        "herrcht.security.account-tokens.max-code-attempts=3"
})
class AccountPasswordSecurityIntegrationTest {

    private static final String INITIAL_PASSWORD = "InitialPassword123";
    private static final String SECOND_PASSWORD = "SecondPassword456";
    private static final String THIRD_PASSWORD = "ThirdPassword789";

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
    @DisplayName("Should allow password change without email code when account has no verified email, and require code once verified")
    void shouldEnforceConditionalEmailCodeOnPasswordChange() throws Exception {
        // 1. Conta com e-mail NÃO verificado (vínculo fraco) troca senha apenas com currentPassword
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("NovaPilot", "nova@herrcht.io", INITIAL_PASSWORD, "pt-BR")
                        )))
                .andExpect(status().isCreated());

        reset(mailOutboxService);
        String token1 = loginAndGetToken("NovaPilot", INITIAL_PASSWORD);

        // Solicitar código sem e-mail verificado retorna 409 VERIFIED_EMAIL_REQUIRED
        mockMvc.perform(post("/api/auth/me/password/request-code")
                        .header("X-Auth-Token", token1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("VERIFIED_EMAIL_REQUIRED")));

        // Troca senha sem código funciona e revoga sessão anterior
        mockMvc.perform(put("/api/auth/me/password")
                        .header("X-Auth-Token", token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest(INITIAL_PASSWORD, SECOND_PASSWORD, null)
                        )))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me")
                        .header("X-Auth-Token", token1))
                .andExpect(status().isUnauthorized());

        // 2. Marca e-mail como verificado (vínculo forte) -> agora exige código enviado por e-mail
        User nova = userRepository.findByNicknameIgnoreCase("NovaPilot").orElseThrow();
        nova.setEmailVerified(true);
        userRepository.saveAndFlush(nova);

        String token2 = loginAndGetToken("NovaPilot", SECOND_PASSWORD);

        // Tentar trocar sem código falha com 400 PASSWORD_VERIFICATION_CODE_REQUIRED
        mockMvc.perform(put("/api/auth/me/password")
                        .header("X-Auth-Token", token2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest(SECOND_PASSWORD, THIRD_PASSWORD, null)
                        )))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("PASSWORD_VERIFICATION_CODE_REQUIRED")));

        // Solicita código por e-mail
        mockMvc.perform(post("/api/auth/me/password/request-code")
                        .header("X-Auth-Token", token2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationSent", is(true)));

        ArgumentCaptor<EnqueueEmailCommand> captor = ArgumentCaptor.forClass(EnqueueEmailCommand.class);
        verify(mailOutboxService).enqueue(captor.capture());
        assertEquals("password-change-code", captor.getValue().templateKey());
        String code = String.valueOf(captor.getValue().variables().get("code"));

        // Troca com código válido conclui com 204 No Content e revoga sessão
        mockMvc.perform(put("/api/auth/me/password")
                        .header("X-Auth-Token", token2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest(SECOND_PASSWORD, THIRD_PASSWORD, code)
                        )))
                .andExpect(status().isNoContent());

        // Login funciona com a nova senha
        loginAndGetToken("NovaPilot", THIRD_PASSWORD);
    }

    @Test
    @DisplayName("Should return identical non-enumerating response on forgot-password and reset verified accounts")
    void shouldExecuteForgotAndResetPasswordWithoutAccountEnumeration() throws Exception {
        // Registra conta verificada e conta não verificada
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("VerifiedUser", "verified@herrcht.io", INITIAL_PASSWORD, "en")
                        )))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("UnverifiedUser", "unverified@herrcht.io", INITIAL_PASSWORD, "en")
                        )))
                .andExpect(status().isCreated());

        User verified = userRepository.findByNicknameIgnoreCase("VerifiedUser").orElseThrow();
        verified.setEmailVerified(true);
        userRepository.saveAndFlush(verified);

        reset(mailOutboxService);

        String expectedMessage = "If an account with that email address is registered and verified, a password recovery code has been sent.";

        // 1. E-mail inexistente -> 200 OK com mensagem neutra, zero e-mails enfileirados
        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("ghost@herrcht.io"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(expectedMessage)));

        // 2. E-mail não verificado -> mesma resposta 200 OK neutra, zero e-mails enfileirados
        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("unverified@herrcht.io"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(expectedMessage)));

        verify(mailOutboxService, never()).enqueue(any());

        // 3. E-mail verificado -> mesma resposta 200 OK neutra, mas enfileira código de recuperação
        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("verified@herrcht.io"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is(expectedMessage)));

        ArgumentCaptor<EnqueueEmailCommand> captor = ArgumentCaptor.forClass(EnqueueEmailCommand.class);
        verify(mailOutboxService, times(1)).enqueue(captor.capture());
        assertEquals("password-reset", captor.getValue().templateKey());
        String resetCode = String.valueOf(captor.getValue().variables().get("code"));

        // 4. Redefine senha com o código recebido e confirma novo login
        mockMvc.perform(post("/api/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ResetPasswordRequest("verified@herrcht.io", resetCode, SECOND_PASSWORD)
                        )))
                .andExpect(status().isNoContent());

        loginAndGetToken("VerifiedUser", SECOND_PASSWORD);
    }

    private String loginAndGetToken(String nickname, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(nickname, password))))
                .andExpect(status().isOk())
                .andReturn();

        String token = result.getResponse().getHeader("X-Auth-Token");
        assertNotNull(token);
        assertFalse(token.isBlank());
        return token;
    }
}