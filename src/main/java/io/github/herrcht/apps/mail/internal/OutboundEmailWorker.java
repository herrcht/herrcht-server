package io.github.herrcht.apps.mail.internal;

import io.github.herrcht.apps.mail.MailDeliveryGateway;
import io.github.herrcht.apps.mail.MailModuleProperties;
import io.github.herrcht.mail.sdks.mail.MailDeliveryException;
import io.github.herrcht.mail.sdks.mail.MailDeliveryResult;
import io.github.herrcht.mail.sdks.mail.OutboundEmail;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "herrcht.mail.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OutboundEmailWorker {

    private final JpaMailOutboxService outboxService;
    private final MailDeliveryGateway deliveryGateway;
    private final MailModuleProperties mailProps;

    @Scheduled(fixedDelayString = "${herrcht.mail.outbox.poll-interval-ms:5000}")
    public void processPendingEmails() {
        if (!deliveryGateway.isMailEnabled()) {
            return;
        }

        List<UUID> claimedIds = outboxService.claimDueBatch(mailProps.getOutbox().getBatchSize());
        for (UUID id : claimedIds) {
            deliverSingle(id);
        }
    }

    public void deliverSingle(UUID id) {
        OutboundEmailEntity entity = outboxService.findById(id).orElse(null);
        if (entity == null || entity.getStatus() != OutboundEmailStatus.PROCESSING) {
            return;
        }

        try {
            OutboundEmail.Builder builder = OutboundEmail.builder()
                    .to(entity.getRecipientEmail())
                    .subject(entity.getSubject())
                    .locale(Locale.forLanguageTag(entity.getLocaleTag()));

            if (entity.getReplyTo() != null) {
                builder.replyTo(entity.getReplyTo());
            }
            if (entity.getTextBody() != null) {
                builder.textBody(entity.getTextBody());
            }
            if (entity.getHtmlBody() != null) {
                builder.htmlBody(entity.getHtmlBody());
            }
            if (entity.getCategory() != null) {
                builder.category(entity.getCategory());
            }
            if (entity.getIdempotencyKey() != null) {
                builder.idempotencyKey(entity.getIdempotencyKey());
            }

            MailDeliveryResult result = deliveryGateway.deliver(builder.build());
            outboxService.markDelivered(id, result);
            log.info("Outbound email id={} accepted by provider '{}' (messageId={})",
                    id, result.providerId(), result.providerMessageId());

        } catch (MailDeliveryException ex) {
            outboxService.recordFailure(id, ex);
        } catch (Exception ex) {
            outboxService.recordFailure(
                    id,
                    MailDeliveryException.transientFailure("Unexpected mail delivery error: " + ex.getMessage(), ex)
            );
        }
    }
}