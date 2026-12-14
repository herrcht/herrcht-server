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
import java.nio.file.*;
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
        Path docsPath = Paths.get(serverProperties.getDocsDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(docsPath);
            if (!Files.isWritable(docsPath)) {
                log.warn(
                        "External docs directory '{}' is not writable by process user '{}' (check host volume ownership/permissions, e.g. UID/GID 1000). Falling back to bundled classpath docs.",
                        docsPath,
                        System.getProperty("user.name")
                );
                return;
            }

            for (String docName : DOC_NAMES) {
                String defaultFileName = formatLocalizedFileName(docName, DEFAULT_LANG);
                Path targetFile = docsPath.resolve(defaultFileName).normalize();
                if (targetFile.startsWith(docsPath) && Files.notExists(targetFile)) {
                    ClassPathResource example = new ClassPathResource("docs-examples/" + docName + ".md");
                    try (InputStream is = example.getInputStream()) {
                        Files.copy(is, targetFile, StandardCopyOption.REPLACE_EXISTING);
                        log.info("Generated default documentation file: {}", targetFile);
                    }
                }
            }
        } catch (AccessDeniedException e) {
            log.warn(
                    "Permission denied while initializing external docs directory '{}' as user '{}' (denied path: '{}', reason: '{}'). Falling back to bundled classpath docs.",
                    docsPath,
                    System.getProperty("user.name"),
                    e.getFile(),
                    e.getReason(),
                    e
            );
        } catch (IOException e) {
            log.warn(
                    "Could not initialize external docs directory '{}' as user '{}' ({}: {}). Falling back to bundled classpath docs.",
                    docsPath,
                    System.getProperty("user.name"),
                    e.getClass().getSimpleName(),
                    e.getMessage(),
                    e
            );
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
        Path docsDir = Paths.get(serverProperties.getDocsDir()).toAbsolutePath().normalize();
        Path localizedPath = docsDir.resolve(formatLocalizedFileName(docName, lang)).normalize();
        Path defaultPath = docsDir.resolve(formatLocalizedFileName(docName, DEFAULT_LANG)).normalize();

        try {
            String rawContent;
            if (localizedPath.startsWith(docsDir) && Files.exists(localizedPath)) {
                rawContent = Files.readString(localizedPath, StandardCharsets.UTF_8);
            } else if (defaultPath.startsWith(docsDir) && Files.exists(defaultPath)) {
                log.debug("Docs localization fallback: doc={}, requestedLang={}, fallbackFile={}",
                        docName, lang, defaultPath.getFileName());
                rawContent = Files.readString(defaultPath, StandardCharsets.UTF_8);
            } else {
                log.debug("Docs classpath fallback: doc={}, requestedLang={}", docName, lang);
                ClassPathResource fallback = new ClassPathResource("docs-examples/" + docName + ".md");
                rawContent = fallback.getContentAsString(StandardCharsets.UTF_8);
            }
            return escapeHtmlBrackets(rawContent);
        } catch (IOException e) {
            log.error(
                    "Failed to read doc '{}' for language '{}' from '{}' ({}: {})",
                    docName,
                    lang,
                    docsDir,
                    e.getClass().getSimpleName(),
                    e.getMessage(),
                    e
            );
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