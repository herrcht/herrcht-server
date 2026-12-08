package io.github.herrcht.status.service;

import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.status.web.dto.ServerStatusResponse;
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
    @DisplayName("Should generate default docs from JAR examples and escape HTML angle brackets")
    void shouldGenerateDocsAndEscapeHtml(@TempDir Path tempDir) throws Exception {
        ServerProperties props = new ServerProperties();
        props.setDocsDir(tempDir.toString());

        ServerDocsService service = new ServerDocsService(props);
        service.ensureDefaultDocsExist();

        assertTrue(Files.exists(tempDir.resolve("welcome.md")));
        assertTrue(Files.exists(tempDir.resolve("motd.md")));
        assertTrue(Files.exists(tempDir.resolve("rules.md")));

        // Inject raw HTML tags into external motd.md to verify escaping
        Files.writeString(tempDir.resolve("motd.md"), "# News <script>alert('xss')</script> > Quote");

        String motd = service.getMotd();
        assertEquals("# News &lt;script&gt;alert('xss')&lt;/script&gt; &gt; Quote", motd);
    }
}