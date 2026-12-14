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

        if ("audit".equalsIgnoreCase(stream)) {
            boolean isAudit = msg != null && (
                    msg.startsWith("Security event")
                            || msg.startsWith("Security audit")
                            || msg.startsWith("Moderation audit")
                            || msg.startsWith("Messaging audit")
            );
            return isAudit ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("chat".equalsIgnoreCase(stream)) {
            boolean isChat = msg != null && msg.startsWith("Chat audit");
            return isChat ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("economy".equalsIgnoreCase(stream)) {
            boolean isEconomy = msg != null && msg.startsWith("Economy audit");
            return isEconomy ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("shell".equalsIgnoreCase(stream)) {
            boolean isShell = msg != null && msg.startsWith("Shell audit");
            return isShell ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("iam".equalsIgnoreCase(stream)) {
            boolean isIam = msg != null && msg.startsWith("Iam audit");
            return isIam ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        return FilterReply.NEUTRAL;
    }
}