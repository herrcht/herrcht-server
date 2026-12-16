package io.github.herrcht.mail;

import io.github.herrcht.mail.internal.JpaMailOutboxService;
import io.github.herrcht.mail.internal.OutboundEmailEntity;
import io.github.herrcht.mail.internal.OutboundEmailRepository;
import io.github.herrcht.mail.internal.OutboundEmailStatus;
import io.github.herrcht.mail.internal.OutboundEmailWorker;
import io.github.herrcht.mail.sdk.MailDeliveryException;
import io.github.herrcht.mail.sdk.MailDeliveryResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "herrcht.mail.outbox.enabled=false",
        "herrcht.mail.outbox.max-attempts=3",
        "herrcht.mail.outbox.initial-backoff-seconds=10"
})
class MailOutboxIntegrationTest {

    @Autowired
    private JpaMailOutboxService outboxService;

    @Autowired
    private OutboundEmailRepository repository;

    @MockitoBean
    private MailDeliveryGateway deliveryGateway;

    @Autowired
    private MailModuleProperties mailProps;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        when(deliveryGateway.isMailEnabled()).thenReturn(true);
    }

    @Test
    @DisplayName("Should enqueue localized email once per idempotencyKey and retry transient failures until delivered")
    void enqueuesIdempotentlyAndRetriesTransientFailure() throws Exception {
        UUID firstId = outboxService.enqueue(EnqueueEmailCommand.of(
                "commander@herrcht.io",
                "verify-email",
                "pt-BR",
                "account-verification",
                "verify:user-1:code-1",
                Map.of(
                        "serverName", "Herrcht",
                        "nickname", "Commander",
                        "code", "654321",
                        "expiresInMinutes", 15
                )
        ));

        // Segunda chamada com mesma idempotencyKey retorna o mesmo ID sem duplicar
        UUID duplicateId = outboxService.enqueue(EnqueueEmailCommand.of(
                "commander@herrcht.io",
                "verify-email",
                "pt-BR",
                "account-verification",
                "verify:user-1:code-1",
                Map.of("serverName", "Herrcht", "nickname", "Commander", "code", "654321", "expiresInMinutes", 15)
        ));

        assertEquals(firstId, duplicateId);
        assertEquals(1, repository.count());

        OutboundEmailEntity queued = repository.findById(firstId).orElseThrow();
        assertEquals("pt-BR", queued.getLocaleTag());
        assertTrue(queued.getSubject().contains("Confirme seu endereço de e-mail"));

        // 1ª tentativa falha com erro transitório -> volta para PENDING com backoff
        when(deliveryGateway.deliver(any()))
                .thenThrow(MailDeliveryException.transientFailure("SMTP 421 temporary failure"))
                .thenReturn(MailDeliveryResult.accepted("smtp", "<msg-999@herrcht.io>"));

        OutboundEmailWorker worker = new OutboundEmailWorker(outboxService, deliveryGateway, mailProps);
        worker.processPendingEmails();

        OutboundEmailEntity afterFirstAttempt = repository.findById(firstId).orElseThrow();
        assertEquals(OutboundEmailStatus.PENDING, afterFirstAttempt.getStatus());
        assertEquals(1, afterFirstAttempt.getAttempts());
        assertTrue(afterFirstAttempt.getNextAttemptAt().isAfter(OffsetDateTime.now().minusSeconds(1)));

        // Simula vencimento do backoff para a 2ª tentativa
        afterFirstAttempt.setNextAttemptAt(OffsetDateTime.now().minusSeconds(1));
        repository.save(afterFirstAttempt);

        worker.processPendingEmails();

        OutboundEmailEntity afterSecondAttempt = repository.findById(firstId).orElseThrow();
        assertEquals(OutboundEmailStatus.DELIVERED_TO_AGENT, afterSecondAttempt.getStatus());
        assertEquals(2, afterSecondAttempt.getAttempts());
        assertEquals("<msg-999@herrcht.io>", afterSecondAttempt.getProviderMessageId());
        assertNotNull(afterSecondAttempt.getDeliveredAt());
    }

    @Test
    @DisplayName("Should mark email as FAILED immediately on permanent delivery error")
    void marksFailedImmediatelyOnPermanentError() throws Exception {
        UUID id = outboxService.enqueue(EnqueueEmailCommand.of(
                "invalid@herrcht.io",
                "verify-email",
                "en",
                "account-verification",
                "verify:user-2:code-1",
                Map.of("serverName", "Herrcht", "nickname", "Pilot", "code", "111222", "expiresInMinutes", 15)
        ));

        when(deliveryGateway.deliver(any()))
                .thenThrow(MailDeliveryException.permanent("550 Mailbox does not exist"));

        OutboundEmailWorker worker = new OutboundEmailWorker(outboxService, deliveryGateway, mailProps);
        worker.processPendingEmails();

        OutboundEmailEntity failed = repository.findById(id).orElseThrow();
        assertEquals(OutboundEmailStatus.FAILED, failed.getStatus());
        assertEquals(1, failed.getAttempts());
        assertTrue(failed.getLastErrorMessage().contains("550"));
        verify(deliveryGateway, times(1)).deliver(any());
    }
}