package io.github.herrcht.apps.mail;

import io.github.herrcht.apps.mail.internal.FileSystemMailTemplateEngine;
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

    @Test
    @DisplayName("Should resolve sibling regional variant (e.g., pt or pt-PT -> pt-BR) before falling back to English")
    void resolvesSiblingRegionalVariantBeforeDefaultLanguage() throws Exception {
        MailModuleProperties props = new MailModuleProperties();
        props.getTemplates().setDir(tempTemplatesDir.toString());

        FileSystemMailTemplateEngine engine = new FileSystemMailTemplateEngine(props);

        // 1. Diretório externo vazio: "pt" e "pt-PT" devem resolver para o bundled "pt-BR" em vez de "en"
        RenderedMailTemplate fromBasePt = engine.render(
                "verify-email",
                "pt",
                Map.of(
                        "serverName", "Herrcht",
                        "nickname", "Comandante",
                        "code", "987654",
                        "expiresInMinutes", 15
                )
        );
        assertEquals("pt-BR", fromBasePt.resolvedLanguage());
        assertEquals("[Herrcht] Confirme seu endereço de e-mail", fromBasePt.subject());

        RenderedMailTemplate fromPtPt = engine.render(
                "verify-email",
                "pt-PT",
                Map.of(
                        "serverName", "Herrcht",
                        "nickname", "Comandante",
                        "code", "987654",
                        "expiresInMinutes", 15
                )
        );
        assertEquals("pt-BR", fromPtPt.resolvedLanguage());
        assertEquals("[Herrcht] Confirme seu endereço de e-mail", fromPtPt.subject());

        // 2. Diretório externo com apenas "es-419": solicitação em "es" deve resolver o externo "es-419"
        Files.writeString(
                tempTemplatesDir.resolve("verify-email.es-419.subject"),
                "[{{serverName}}] Confirma tu correo",
                StandardCharsets.UTF_8
        );
        Files.writeString(
                tempTemplatesDir.resolve("verify-email.es-419.txt"),
                "Hola {{nickname}}, tu código es {{code}}",
                StandardCharsets.UTF_8
        );

        RenderedMailTemplate fromBaseEs = engine.render(
                "verify-email",
                "es",
                Map.of(
                        "serverName", "Herrcht",
                        "nickname", "Piloto",
                        "code", "321654"
                )
        );
        assertEquals("es-419", fromBaseEs.resolvedLanguage());
        assertEquals("[Herrcht] Confirma tu correo", fromBaseEs.subject());
        assertEquals("Hola Piloto, tu código es 321654", fromBaseEs.textBody());
    }
}