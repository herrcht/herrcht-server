package io.github.herrcht.shared.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.filter.Filter;
import ch.qos.logback.core.spi.FilterReply;
import lombok.Setter;

@Setter
public class LogStreamFilter extends Filter<ILoggingEvent> {

    private String stream;

    @Override
    public FilterReply decide(ILoggingEvent event) {
        if (!isStarted() || event == null) {
            return FilterReply.NEUTRAL;
        }

        String msg = event.getFormattedMessage();
        String logger = event.getLoggerName();

        if ("audit".equalsIgnoreCase(stream)) {
            boolean isAudit = (msg != null && (
                    msg.startsWith("Security audit")
                            || msg.startsWith("Security event")
                            || msg.startsWith("Moderation audit")
                            || msg.startsWith("Messaging audit")
            )) || (logger != null && logger.contains("AdminShell"));

            return isAudit ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("chat".equalsIgnoreCase(stream)) {
            boolean isChat = msg != null && msg.startsWith("Chat audit");
            return isChat ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        return FilterReply.NEUTRAL;
    }
}