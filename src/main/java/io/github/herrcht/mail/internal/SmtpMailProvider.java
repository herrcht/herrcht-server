package io.github.herrcht.mail.internal;

import io.github.herrcht.mail.sdk.MailDeliveryException;
import io.github.herrcht.mail.sdk.MailDeliveryResult;
import io.github.herrcht.mail.sdk.MailProvider;
import io.github.herrcht.mail.sdk.MailProviderConfig;
import io.github.herrcht.mail.sdk.MailProviderHealth;
import io.github.herrcht.mail.sdk.OutboundEmail;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.UUID;

public class SmtpMailProvider implements MailProvider {

    public static final String ID = "smtp";

    private JavaMailSenderImpl mailSender;
    private String fromAddress;
    private String fromName;
    private String defaultReplyTo;

    @Override
    public String providerId() {
        return ID;
    }

    @Override
    public void initialize(MailProviderConfig config) throws MailDeliveryException {
        this.fromAddress = config.fromAddress()
                .orElseThrow(() -> MailDeliveryException.permanent(
                        "HERRCHT_MAIL_FROM_ADDRESS is required when HERRCHT_MAIL_PROVIDER=smtp"
                ));
        this.fromName = config.fromName().orElse("Herrcht");
        this.defaultReplyTo = config.replyTo().orElse(null);

        String host = config.requireString("host");
        int port = config.getInt("port", 587);
        String username = config.getString("username").orElse(null);
        String password = config.getString("password").orElse(null);
        boolean auth = config.getBoolean("auth", true);
        boolean starttls = config.getBoolean("starttls", true);
        boolean ssl = config.getBoolean("ssl", false);
        int connectionTimeoutMs = config.getInt("connectionTimeoutMs", 5000);
        int timeoutMs = config.getInt("timeoutMs", 10000);

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
        if (username != null) {
            sender.setUsername(username);
        }
        if (password != null) {
            sender.setPassword(password);
        }

        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", Boolean.toString(auth && username != null));
        props.put("mail.smtp.starttls.enable", Boolean.toString(starttls));
        props.put("mail.smtp.starttls.required", Boolean.toString(starttls && !ssl));
        props.put("mail.smtp.ssl.enable", Boolean.toString(ssl));
        props.put("mail.smtp.connectiontimeout", Integer.toString(connectionTimeoutMs));
        props.put("mail.smtp.timeout", Integer.toString(timeoutMs));
        props.put("mail.smtp.writetimeout", Integer.toString(timeoutMs));

        this.mailSender = sender;
    }

    @Override
    public MailProviderHealth healthCheck() {
        if (mailSender == null) {
            return MailProviderHealth.unhealthy(ID, "SMTP provider not initialized");
        }
        try {
            mailSender.testConnection();
            return MailProviderHealth.healthy(
                    ID,
                    "Connected to SMTP relay " + mailSender.getHost() + ":" + mailSender.getPort()
            );
        } catch (MessagingException ex) {
            return MailProviderHealth.unhealthy(ID, "SMTP connection check failed: " + ex.getMessage());
        }
    }

    @Override
    public MailDeliveryResult send(OutboundEmail email) throws MailDeliveryException {
        if (mailSender == null) {
            throw MailDeliveryException.permanent("SMTP provider is not initialized");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            boolean multipart = email.textBody().isPresent() && email.htmlBody().isPresent();
            MimeMessageHelper helper = new MimeMessageHelper(message, multipart, StandardCharsets.UTF_8.name());

            helper.setFrom(new InternetAddress(fromAddress, fromName, StandardCharsets.UTF_8.name()));
            helper.setTo(email.to());

            String effectiveReplyTo = email.replyTo().orElse(defaultReplyTo);
            if (effectiveReplyTo != null) {
                helper.setReplyTo(effectiveReplyTo);
            }

            helper.setSubject(email.subject());

            if (multipart) {
                helper.setText(email.textBody().orElseThrow(), email.htmlBody().orElseThrow());
            } else if (email.htmlBody().isPresent()) {
                helper.setText(email.htmlBody().orElseThrow(), true);
            } else {
                helper.setText(email.textBody().orElseThrow(), false);
            }

            if (email.category().isPresent()) {
                message.setHeader("X-Herrcht-Category", email.category().orElseThrow());
            }
            if (email.idempotencyKey().isPresent()) {
                message.setHeader("X-Herrcht-Idempotency-Key", email.idempotencyKey().orElseThrow());
            }

            message.saveChanges();
            String messageId = message.getMessageID();
            if (messageId == null || messageId.isBlank()) {
                messageId = "<" + UUID.randomUUID() + "@herrcht.local>";
                message.setHeader("Message-ID", messageId);
            }

            mailSender.send(message);
            return MailDeliveryResult.accepted(ID, messageId);

        } catch (MailAuthenticationException | AuthenticationFailedException ex) {
            throw MailDeliveryException.permanent("SMTP authentication failed: " + ex.getMessage(), ex);
        } catch (UnsupportedEncodingException | IllegalArgumentException ex) {
            throw MailDeliveryException.permanent("Invalid email address or encoding: " + ex.getMessage(), ex);
        } catch (MailSendException ex) {
            boolean transientFailure = isTransientSmtpFailure(ex);
            throw new MailDeliveryException(
                    "SMTP delivery failed: " + ex.getMessage(),
                    transientFailure,
                    ex
            );
        } catch (MessagingException | MailException ex) {
            throw MailDeliveryException.transientFailure("Transient SMTP error: " + ex.getMessage(), ex);
        }
    }

    private boolean isTransientSmtpFailure(MailSendException ex) {
        for (Exception failed : ex.getFailedMessages().values()) {
            if (failed instanceof SendFailedException sfe && sfe.getNextException() != null) {
                String msg = sfe.getNextException().getMessage();
                if (msg != null && msg.matches(".*\\b5[0-9]{2}\\b.*")) {
                    return false; // Código SMTP 5xx (ex.: mailbox inexistente / bloqueado)
                }
            }
        }
        return true; // Falhas de rede, timeout ou SMTP 4xx são transitórias
    }
}