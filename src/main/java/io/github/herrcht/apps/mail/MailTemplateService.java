package io.github.herrcht.apps.mail;

import java.util.Map;

/**
 * Porta pública do módulo {@code mail} para resolução e renderização de templates
 * externos e embutidos no formato {@code {assunto}.{code_language}.{extensão}}.
 */
public interface MailTemplateService {

    /**
     * Resolve e renderiza o template identificado por {@code templateKey} para o
     * idioma preferido do usuário, aplicando fallback hierárquico.
     *
     * @param templateKey       identificador lógico do assunto (ex.: {@code "verify-email"})
     * @param preferredLanguage tag BCP-47 do usuário (pode ser {@code null})
     * @param variables         mapa de variáveis {@code {{chave}}} a interpolar
     * @return template renderizado com assunto, texto puro e/ou HTML
     */
    RenderedMailTemplate render(
            String templateKey,
            String preferredLanguage,
            Map<String, Object> variables
    );
}