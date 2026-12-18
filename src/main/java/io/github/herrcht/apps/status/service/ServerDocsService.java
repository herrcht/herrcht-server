package io.github.herrcht.apps.status.service;

import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.status.domain.SupportedLanguage;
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

            int generatedCount = 0;
            for (String docName : DOC_NAMES) {
                String defaultFileName = formatLocalizedFileName(docName, DEFAULT_LANG);
                Path targetFile = docsPath.resolve(defaultFileName).normalize();
                if (targetFile.startsWith(docsPath) && Files.notExists(targetFile)) {
                    ClassPathResource example = new ClassPathResource("docs-examples/" + docName + ".md");
                    try (InputStream is = example.getInputStream()) {
                        Files.copy(is, targetFile, StandardCopyOption.REPLACE_EXISTING);
                        generatedCount++;
                        log.info("Generated default documentation file: {}", targetFile);
                    }
                }
            }
            log.info("Server docs directory ready: path={}, defaultLang={}, generatedDefaults={}",
                    docsPath, DEFAULT_LANG, generatedCount);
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

        if (!localizedPath.startsWith(docsDir) || !defaultPath.startsWith(docsDir)) {
            log.warn("Security audit [DOCS_PATH_TRAVERSAL_BLOCKED]: doc={}, requestedLang={}",
                    docName, sanitizeForLog(lang));
            return "";
        }

        try {
            String rawContent;
            if (Files.exists(localizedPath)) {
                rawContent = Files.readString(localizedPath, StandardCharsets.UTF_8);
            } else if (Files.exists(defaultPath)) {
                log.debug("Docs localization fallback: doc={}, requestedLang={}, fallbackFile={}",
                        docName, sanitizeForLog(lang), defaultPath.getFileName());
                rawContent = Files.readString(defaultPath, StandardCharsets.UTF_8);
            } else {
                log.debug("Docs classpath fallback: doc={}, requestedLang={}", docName, sanitizeForLog(lang));
                ClassPathResource fallback = new ClassPathResource("docs-examples/" + docName + ".md");
                rawContent = fallback.getContentAsString(StandardCharsets.UTF_8);
            }
            return escapeHtmlBrackets(rawContent);
        } catch (IOException e) {
            log.error(
                    "Failed to read doc '{}' for language '{}' from '{}' ({}: {})",
                    docName,
                    sanitizeForLog(lang),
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

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}", " ");
    }
}