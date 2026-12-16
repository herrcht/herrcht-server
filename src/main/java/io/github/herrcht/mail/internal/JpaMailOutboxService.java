package io.github.herrcht.mail.internal;

import io.github.herrcht.mail.EnqueueEmailCommand;
import io.github.herrcht.mail.MailDeliveryGateway;
import io.github.herrcht.mail.MailModuleProperties;
import io.github.herrcht.mail.MailOutboxService;
import io.github.herrcht.mail.MailTemplateService;
import io.github.herrcht.mail.RenderedMailTemplate;
import io.github.herrcht.mail.sdk.MailDeliveryException;
import io.github.herrcht.mail.sdk.MailDeliveryResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class JpaMailOutboxService implements MailOutboxService {

    private final OutboundEmailRepository repository;
    private final MailTemplateService templateService;
    private final MailDeliveryGateway deliveryGateway;
    private final MailModuleProperties mailProps;

    @Override
    @Transactional
    public UUID enqueue(EnqueueEmailCommand command) {
        if (command == null || command.recipientEmail() == null || command.recipientEmail().isBlank()) {
            throw new IllegalArgumentException("recipientEmail must not be blank");
        }
        if (!deliveryGateway.isMailEnabled()) {
            throw new IllegalStateException("Cannot enqueue outbound email because mail delivery is disabled");
        }

        if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
            Optional<OutboundEmailEntity> existing = repository.findByIdempotencyKey(command.idempotencyKey().trim());
            if (existing.isPresent()) {
                return existing.get().getId();
            }
        }

        RenderedMailTemplate rendered = templateService.render(
                command.templateKey(),
                command.preferredLanguage(),
                command.variables()
        );

        OffsetDateTime now = OffsetDateTime.now();
        OutboundEmailEntity entity = OutboundEmailEntity.builder()
                .recipientEmail(command.recipientEmail().trim())
                .replyTo(normalizeBlank(command.replyTo()))
                .subject(rendered.subject())
                .textBody(rendered.textBody())
                .htmlBody(rendered.htmlBody())
                .category(normalizeBlank(command.category()))
                .idempotencyKey(normalizeBlank(command.idempotencyKey()))
                .localeTag(rendered.resolvedLanguage())
                .status(OutboundEmailStatus.PENDING)
                .attempts(0)
                .maxAttempts(Math.max(1, mailProps.getOutbox().getMaxAttempts()))
                .nextAttemptAt(now)
                .build();

        OutboundEmailEntity saved = repository.save(entity);
        log.debug("Enqueued outbound email id={}, category={}, locale={}",
                saved.getId(), saved.getCategory(), saved.getLocaleTag());
        return saved.getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<UUID> claimDueBatch(int batchSize) {
        OffsetDateTime now = OffsetDateTime.now();
        recoverStaleProcessing(now);

        List<OutboundEmailEntity> due = repository
                .findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                        OutboundEmailStatus.PENDING,
                        now,
                        PageRequest.of(0, Math.max(1, batchSize))
                );

        for (OutboundEmailEntity item : due) {
            item.setStatus(OutboundEmailStatus.PROCESSING);
            item.setProcessingStartedAt(now);
        }
        repository.saveAll(due);
        return due.stream().map(OutboundEmailEntity::getId).toList();
    }

    @Transactional(readOnly = true)
    public Optional<OutboundEmailEntity> findById(UUID id) {
        return repository.findById(id);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markDelivered(UUID id, MailDeliveryResult result) {
        repository.findById(id).ifPresent(entity -> {
            entity.setStatus(OutboundEmailStatus.DELIVERED_TO_AGENT);
            entity.setAttempts(entity.getAttempts() + 1);
            entity.setProcessingStartedAt(null);
            entity.setDeliveredAt(OffsetDateTime.now());
            entity.setProviderId(result.providerId());
            entity.setProviderMessageId(result.providerMessageId());
            entity.setLastErrorCode(null);
            entity.setLastErrorMessage(null);
            repository.save(entity);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(UUID id, MailDeliveryException error) {
        repository.findById(id).ifPresent(entity -> {
            int nextAttempts = entity.getAttempts() + 1;
            entity.setAttempts(nextAttempts);
            entity.setProcessingStartedAt(null);
            entity.setLastErrorCode(truncate(error.getProviderErrorCode(), 64));
            entity.setLastErrorMessage(truncate(error.getMessage(), 1000));

            if (error.isTransient() && nextAttempts < entity.getMaxAttempts()) {
                long backoffSeconds = computeBackoffSeconds(nextAttempts);
                entity.setStatus(OutboundEmailStatus.PENDING);
                entity.setNextAttemptAt(OffsetDateTime.now().plusSeconds(backoffSeconds));
                log.warn("Transient failure delivering outbound email id={} (attempt {}/{}). Retrying in {}s: {}",
                        id, nextAttempts, entity.getMaxAttempts(), backoffSeconds, error.getMessage());
            } else {
                entity.setStatus(OutboundEmailStatus.FAILED);
                log.error("Permanent failure delivering outbound email id={} (attempt {}/{}, transient={}): {}",
                        id, nextAttempts, entity.getMaxAttempts(), error.isTransient(), error.getMessage());
            }
            repository.save(entity);
        });
    }

    private void recoverStaleProcessing(OffsetDateTime now) {
        long staleSeconds = Math.max(30L, mailProps.getOutbox().getStaleProcessingSeconds());
        OffsetDateTime threshold = now.minusSeconds(staleSeconds);
        List<OutboundEmailEntity> stale = repository.findByStatusAndProcessingStartedAtBefore(
                OutboundEmailStatus.PROCESSING,
                threshold
        );
        for (OutboundEmailEntity item : stale) {
            int nextAttempts = item.getAttempts() + 1;
            item.setAttempts(nextAttempts);
            item.setProcessingStartedAt(null);
            item.setLastErrorMessage("Recovered after stale processing state (worker interrupted)");
            if (nextAttempts < item.getMaxAttempts()) {
                item.setStatus(OutboundEmailStatus.PENDING);
                item.setNextAttemptAt(now);
            } else {
                item.setStatus(OutboundEmailStatus.FAILED);
            }
        }
        if (!stale.isEmpty()) {
            repository.saveAll(stale);
            log.warn("Recovered {} stale PROCESSING outbound emails", stale.size());
        }
    }

    long computeBackoffSeconds(int attemptNumber) {
        long initial = Math.max(1L, mailProps.getOutbox().getInitialBackoffSeconds());
        long max = Math.max(initial, mailProps.getOutbox().getMaxBackoffSeconds());
        int shift = Math.min(20, Math.max(0, attemptNumber - 1));
        long delay = initial * (1L << shift);
        return Math.min(delay, max);
    }

    private static String normalizeBlank(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}