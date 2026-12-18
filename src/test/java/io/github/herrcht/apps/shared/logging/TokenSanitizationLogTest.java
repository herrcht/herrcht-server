package io.github.herrcht.apps.shared.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

class TokenSanitizationLogTest {

    @Test
    void sanitizeForLog_masksSensitiveQueryParameters() {
        String raw = "/ws/chat?token=abc123&access_token=xyz789&session=sess456&channel=global";
        String sanitized = LogContextHelper.sanitizeForLog(raw);

        assertThat(sanitized)
                .doesNotContain("abc123")
                .doesNotContain("xyz789")
                .doesNotContain("sess456")
                .contains("token=REDACTED")
                .contains("access_token=REDACTED")
                .contains("session=REDACTED")
                .contains("channel=global");
    }

    @Test
    void exceptionLog_doesNotExposeRawTokenInMessageOrStackTrace() {
        String secret = "ws_token_uuid_123456";
        Logger logger = (Logger) LoggerFactory.getLogger(TokenSanitizationLogTest.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            RuntimeException ex = new RuntimeException("Handshake failed for " + LogContextHelper.sanitizeForLog("/ws/chat?token=" + secret));
            logger.error("Dispatcher failure on {}", LogContextHelper.sanitizeForLog("/ws/chat?token=" + secret), ex);

            assertThat(appender.list).hasSize(1);
            ILoggingEvent event = appender.list.getFirst();
            String formatted = event.getFormattedMessage();
            String throwableMessage = event.getThrowableProxy() != null ? event.getThrowableProxy().getMessage() : "";

            assertThat(formatted).doesNotContain(secret).contains("token=REDACTED");
            assertThat(throwableMessage).doesNotContain(secret).contains("token=REDACTED");
        } finally {
            logger.detachAppender(appender);
        }
    }
}