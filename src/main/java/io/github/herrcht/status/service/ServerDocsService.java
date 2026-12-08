package io.github.herrcht.status.service;

import io.github.herrcht.shared.config.ServerProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ServerDocsService {

    private static final List<String> DOC_FILES = List.of("welcome.md", "motd.md", "rules.md");
    private final ServerProperties serverProperties;

    @PostConstruct
    public void ensureDefaultDocsExist() {
        Path docsPath = Paths.get(serverProperties.getDocsDir());
        try {
            Files.createDirectories(docsPath);
            for (String fileName : DOC_FILES) {
                Path targetFile = docsPath.resolve(fileName);
                if (Files.notExists(targetFile)) {
                    ClassPathResource example = new ClassPathResource("docs-examples/" + fileName);
                    try (InputStream is = example.getInputStream()) {
                        Files.copy(is, targetFile, StandardCopyOption.REPLACE_EXISTING);
                        log.info("Generated default documentation file: {}", targetFile.toAbsolutePath());
                    }
                }
            }
        } catch (IOException e) {
            log.warn("Could not initialize external docs directory at {}: {}", docsPath, e.getMessage());
        }
    }

    public String getWelcome() {
        return readDoc("welcome.md");
    }

    public String getMotd() {
        return readDoc("motd.md");
    }

    public String getRules() {
        return readDoc("rules.md");
    }

    private String readDoc(String fileName) {
        Path filePath = Paths.get(serverProperties.getDocsDir()).resolve(fileName);
        try {
            String rawContent;
            if (Files.exists(filePath)) {
                rawContent = Files.readString(filePath, StandardCharsets.UTF_8);
            } else {
                ClassPathResource fallback = new ClassPathResource("docs-examples/" + fileName);
                rawContent = fallback.getContentAsString(StandardCharsets.UTF_8);
            }
            return escapeHtmlBrackets(rawContent);
        } catch (IOException e) {
            log.error("Failed to read doc file {}", fileName, e);
            return "";
        }
    }

    private String escapeHtmlBrackets(String content) {
        if (content == null) {
            return "";
        }
        return content
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}