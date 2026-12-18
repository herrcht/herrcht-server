package io.github.herrcht.apps.mail;

/**
 * Resultado renderizado de um template de e-mail para um idioma específico.
 */
public record RenderedMailTemplate(
        String templateKey,
        String resolvedLanguage,
        String subject,
        String textBody,
        String htmlBody
) {
}