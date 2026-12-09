package io.github.herrcht.status.service;

import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.status.domain.SupportedLanguage;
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

    private static final List<String> DOC_NAMES = List.of("welcome", "motd", "rules");
    private static final String DEFAULT_LANG = SupportedLanguage.DEFAULT.getCode();

    private final ServerProperties serverProperties;

    @PostConstruct
    public void ensureDefaultDocsExist() {
        Path docsPath = Paths.get(serverProperties.getDocsDir());
        try {
            Files.createDirectories(docsPath);
            for (String docName : DOC_NAMES) {
                String defaultFileName = formatLocalizedFileName(docName, DEFAULT_LANG);
                Path targetFile = docsPath.resolve(defaultFileName);
                if (Files.notExists(targetFile)) {
                    ClassPathResource example = new ClassPathResource("docs-examples/" + docName + ".md");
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

    public String getWelcome(String resolvedLanguage) {
        return readDoc("welcome", resolvedLanguage);
    }

    public String getMotd(String resolvedLanguage) {
        return readDoc("motd", resolvedLanguage);
    }

    public String getRules(String resolvedLanguage) {
        return readDoc("rules", resolvedLanguage);
    }

    private String readDoc(String docName, String resolvedLanguage) {
        String lang = SupportedLanguage.resolveCode(resolvedLanguage);
        Path docsDir = Paths.get(serverProperties.getDocsDir());
        Path localizedPath = docsDir.resolve(formatLocalizedFileName(docName, lang));
        Path defaultPath = docsDir.resolve(formatLocalizedFileName(docName, DEFAULT_LANG));

        try {
            String rawContent;
            if (Files.exists(localizedPath)) {
                rawContent = Files.readString(localizedPath, StandardCharsets.UTF_8);
            } else if (Files.exists(defaultPath)) {
                rawContent = Files.readString(defaultPath, StandardCharsets.UTF_8);
            } else {
                ClassPathResource fallback = new ClassPathResource("docs-examples/" + docName + ".md");
                rawContent = fallback.getContentAsString(StandardCharsets.UTF_8);
            }
            return escapeHtmlBrackets(rawContent);
        } catch (IOException e) {
            log.error("Failed to read doc '{}' for language '{}'", docName, lang, e);
            return "";
        }
    }

    private String formatLocalizedFileName(String docName, String langCode) {
        return docName + "." + langCode + ".md";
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