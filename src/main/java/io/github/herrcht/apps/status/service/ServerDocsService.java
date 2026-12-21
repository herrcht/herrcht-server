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

        // 1. Caminho de leitura-primeiro: se o diretório já existe, não exige permissão de escrita.
        if (Files.exists(docsPath)) {
            if (!Files.isDirectory(docsPath)) {
                log.warn(
                        "Docs path '{}' exists but is not a directory. Falling back to bundled classpath docs.",
                        docsPath
                );
                return;
            }

            if (Files.isReadable(docsPath) && allDefaultDocsPresent(docsPath)) {
                log.info(
                        "Server docs directory ready (read-only/existing): path={}, defaultLang={}, generatedDefaults=0",
                        docsPath,
                        DEFAULT_LANG
                );
                return;
            }
        } else {
            // 2. Escrita só quando o diretório não existe.
            try {
                Files.createDirectories(docsPath);
            } catch (AccessDeniedException e) {
                log.warn(
                        "Permission denied while creating docs directory '{}' as user '{}' (denied path: '{}', reason: '{}'). Falling back to bundled classpath docs.",
                        docsPath,
                        System.getProperty("user.name"),
                        e.getFile(),
                        e.getReason()
                );
                return;
            } catch (IOException e) {
                log.warn(
                        "Could not create docs directory '{}' as user '{}' ({}: {}). Falling back to bundled classpath docs.",
                        docsPath,
                        System.getProperty("user.name"),
                        e.getClass().getSimpleName(),
                        e.getMessage()
                );
                return;
            }
        }

        // 3. Seed apenas dos arquivos padrão ausentes, se o diretório permitir escrita.
        if (!Files.isWritable(docsPath)) {
            log.info(
                    "Docs directory '{}' is not writable by user '{}' (e.g. read-only mount); skipping default seed and reading existing/classpath docs.",
                    docsPath,
                    System.getProperty("user.name")
            );
            return;
        }

        int generatedCount = 0;
        for (String docName : DOC_NAMES) {
            Path targetFile = resolveDefaultDocPath(docsPath, docName);
            if (targetFile == null || Files.exists(targetFile)) {
                continue;
            }

            ClassPathResource example = new ClassPathResource("docs-examples/" + docName + ".md");
            try (InputStream is = example.getInputStream()) {
                Files.copy(is, targetFile);
                generatedCount++;
                log.info("Generated default documentation file: {}", targetFile);
            } catch (AccessDeniedException e) {
                log.warn(
                        "Permission denied while seeding default doc '{}' in '{}' as user '{}'.",
                        targetFile.getFileName(),
                        docsPath,
                        System.getProperty("user.name")
                );
            } catch (IOException e) {
                log.warn(
                        "Could not seed default doc '{}' in '{}' ({}: {}).",
                        targetFile.getFileName(),
                        docsPath,
                        e.getClass().getSimpleName(),
                        e.getMessage()
                );
            }
        }

        log.info(
                "Server docs directory ready: path={}, defaultLang={}, generatedDefaults={}",
                docsPath,
                DEFAULT_LANG,
                generatedCount
        );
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

    private boolean allDefaultDocsPresent(Path docsPath) {
        for (String docName : DOC_NAMES) {
            Path targetFile = resolveDefaultDocPath(docsPath, docName);
            if (targetFile == null || !Files.isRegularFile(targetFile)) {
                return false;
            }
        }
        return true;
    }

    private Path resolveDefaultDocPath(Path docsDir, String docName) {
        String defaultFileName = formatLocalizedFileName(docName, DEFAULT_LANG);
        Path targetFile = docsDir.resolve(defaultFileName).normalize();
        return targetFile.startsWith(docsDir) ? targetFile : null;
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
            if (Files.isRegularFile(localizedPath)) {
                rawContent = Files.readString(localizedPath, StandardCharsets.UTF_8);
            } else if (Files.isRegularFile(defaultPath)) {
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