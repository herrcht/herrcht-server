package io.github.herrcht.apps.status.service;

import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.status.web.dto.ServerStatusResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ServerDocsAndLinksTest {

    @Test
    @DisplayName("Should validate URLs in LinksDto and nullify invalid or unsafe values")
    void shouldSanitizeLinksDto() {
        var links = new ServerStatusResponse.LinksDto(
                "https://example.com/home",
                "javascript:alert(1)",
                "   "
        );

        assertEquals("https://example.com/home", links.homepageUrl());
        assertNull(links.termsOfServiceUrl());
        assertNull(links.codeOfConductUrl());
    }

    @Test
    @DisplayName("Should generate default .en.md docs, serve localized files, fallback to 'en', and escape HTML brackets")
    void shouldGenerateDocsLocalizeAndEscapeHtml(@TempDir Path tempDir) throws Exception {
        ServerProperties props = new ServerProperties();
        props.setDocsDir(tempDir.toString());

        ServerDocsService service = new ServerDocsService(props);
        service.ensureDefaultDocsExist();

        assertTrue(Files.exists(tempDir.resolve("welcome.en.md")));
        assertTrue(Files.exists(tempDir.resolve("motd.en.md")));
        assertTrue(Files.exists(tempDir.resolve("rules.en.md")));
        assertFalse(Files.exists(tempDir.resolve("welcome.md")));

        // Inject raw HTML tags into external motd.en.md to verify escaping
        Files.writeString(tempDir.resolve("motd.en.md"), "# News <script>alert('xss')</script> > Quote");
        assertEquals("# News &lt;script&gt;alert('xss')&lt;/script&gt; &gt; Quote", service.getMotd("en"));

        // Create localized Portuguese MOTD and keep welcome/rules only in English
        Files.writeString(tempDir.resolve("motd.pt.md"), "# Novidades <em-breve>");

        assertEquals("# Novidades &lt;em-breve&gt;", service.getMotd("pt"));
        // Missing welcome.pt.md and rules.pt.md must fallback to .en.md
        assertEquals(service.getWelcome("en"), service.getWelcome("pt"));
        assertEquals(service.getRules("en"), service.getRules("pt"));

        // Unsupported language falls back to 'en'
        assertEquals("# News &lt;script&gt;alert('xss')&lt;/script&gt; &gt; Quote", service.getMotd("zz"));
    }
}