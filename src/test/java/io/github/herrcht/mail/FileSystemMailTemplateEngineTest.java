package io.github.herrcht.mail;

import io.github.herrcht.mail.internal.FileSystemMailTemplateEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FileSystemMailTemplateEngineTest {

    @TempDir
    Path tempTemplatesDir;

    @Test
    @DisplayName("Should resolve external template with language fallback and escape HTML variables")
    void resolvesExternalTemplateWithLanguageFallbackAndEscapesHtml() throws Exception {
        Files.writeString(
                tempTemplatesDir.resolve("verify-email.pt.subject"),
                "[{{serverName}}] Código para {{nickname}}\nInjected-Header: evil",
                StandardCharsets.UTF_8
        );
        Files.writeString(
                tempTemplatesDir.resolve("verify-email.pt.html"),
                "<p>Olá {{nickname}}, código: <b>{{code}}</b></p>",
                StandardCharsets.UTF_8
        );
        Files.writeString(
                tempTemplatesDir.resolve("verify-email.pt.txt"),
                "Olá {{nickname}}, código: {{code}}",
                StandardCharsets.UTF_8
        );

        MailModuleProperties props = new MailModuleProperties();
        props.getTemplates().setDir(tempTemplatesDir.toString());

        FileSystemMailTemplateEngine engine = new FileSystemMailTemplateEngine(props);

        // Solicita pt-BR -> cai para o arquivo externo verify-email.pt.*
        RenderedMailTemplate rendered = engine.render(
                "verify-email",
                "pt-BR",
                Map.of(
                        "serverName", "Herrcht Alpha",
                        "nickname", "<script>alert(1)</script>",
                        "code", "849201"
                )
        );

        assertEquals("pt", rendered.resolvedLanguage());
        assertFalse(rendered.subject().contains("\n"));
        assertTrue(rendered.subject().startsWith("[Herrcht Alpha] Código para <script>alert(1)</script>"));
        assertTrue(rendered.htmlBody().contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertTrue(rendered.textBody().contains("Olá <script>alert(1)</script>, código: 849201"));
    }

    @Test
    @DisplayName("Should fall back to bundled classpath templates when external directory has no match")
    void fallsBackToBundledTemplatesWhenExternalDirectoryIsEmpty() {
        MailModuleProperties props = new MailModuleProperties();
        props.getTemplates().setDir(tempTemplatesDir.toString());

        FileSystemMailTemplateEngine engine = new FileSystemMailTemplateEngine(props);

        RenderedMailTemplate rendered = engine.render(
                "verify-email",
                "fr-FR",
                Map.of(
                        "serverName", "Herrcht",
                        "nickname", "Commander",
                        "code", "123456",
                        "expiresInMinutes", 15
                )
        );

        assertEquals("en", rendered.resolvedLanguage());
        assertEquals("[Herrcht] Verify your email address", rendered.subject());
        assertNotNull(rendered.htmlBody());
        assertNotNull(rendered.textBody());
    }

    @Test
    @DisplayName("Should reject unsafe template keys to prevent path traversal")
    void rejectsUnsafeTemplateKeys() {
        MailModuleProperties props = new MailModuleProperties();
        props.getTemplates().setDir(tempTemplatesDir.toString());

        FileSystemMailTemplateEngine engine = new FileSystemMailTemplateEngine(props);

        assertThrows(IllegalArgumentException.class, () ->
                engine.render("../secret", "en", Map.of())
        );
    }
}