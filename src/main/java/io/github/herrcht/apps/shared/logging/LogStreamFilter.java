package io.github.herrcht.apps.shared.logging;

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

        if ("access".equalsIgnoreCase(stream)){
            return isAccessMessage(msg) ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("audit".equalsIgnoreCase(stream)) {
            return isAuditMessage(msg) ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("chat".equalsIgnoreCase(stream)) {
            return isChatMessage(msg) ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("economy".equalsIgnoreCase(stream)) {
            return isEconomyMessage(msg) ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("shell".equalsIgnoreCase(stream)) {
            return isShellMessage(msg) ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("iam".equalsIgnoreCase(stream)) {
            return isIamMessage(msg) ? FilterReply.ACCEPT : FilterReply.DENY;
        }

        if ("application".equalsIgnoreCase(stream)) {
            boolean isSpecialized = isAuditMessage(msg)
                    || isAccessMessage(msg)
                    || isAuditMessage(msg)
                    || isChatMessage(msg)
                    || isEconomyMessage(msg)
                    || isShellMessage(msg)
                    || isIamMessage(msg);
            return isSpecialized ? FilterReply.DENY : FilterReply.ACCEPT;
        }

        return FilterReply.NEUTRAL;
    }

    private static boolean isAccessMessage(String msg){
        return msg != null && msg.startsWith("Access log");
    }

    private static boolean isAuditMessage(String msg) {
        return msg != null && (
                msg.startsWith("Security event")
                        || msg.startsWith("Security audit")
                        || msg.startsWith("Security warning")
                        || msg.startsWith("Moderation audit")
                        || msg.startsWith("Messaging audit")
        );
    }

    private static boolean isChatMessage(String msg) {
        return msg != null && msg.startsWith("Chat audit");
    }

    private static boolean isEconomyMessage(String msg) {
        return msg != null && msg.startsWith("Economy audit");
    }

    private static boolean isShellMessage(String msg) {
        return msg != null && msg.startsWith("Shell audit");
    }

    private static boolean isIamMessage(String msg) {
        return msg != null && msg.startsWith("Iam audit");
    }
}