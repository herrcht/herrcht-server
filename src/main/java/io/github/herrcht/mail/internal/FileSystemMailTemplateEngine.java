package io.github.herrcht.mail.internal;

import io.github.herrcht.mail.MailModuleProperties;
import io.github.herrcht.mail.MailTemplateService;
import io.github.herrcht.mail.RenderedMailTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileSystemMailTemplateEngine implements MailTemplateService {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*}}");
    private static final Pattern SAFE_KEY_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]+$");

    private final MailModuleProperties mailProps;

    @Override
    public RenderedMailTemplate render(
            String templateKey,
            String preferredLanguage,
            Map<String, Object> variables
    ) {
        if (templateKey == null || !SAFE_KEY_PATTERN.matcher(templateKey).matches()) {
            throw new IllegalArgumentException("Invalid mail template key: " + templateKey);
        }

        List<String> languageCandidates = buildFallbackChain(preferredLanguage);
        Path externalDir = Path.of(mailProps.getTemplates().getDir()).toAbsolutePath().normalize();

        // 1. Busca no diretório externo seguindo a cadeia de fallback de idiomas
        for (String lang : languageCandidates) {
            Optional<RawTemplateBundle> external = tryLoadFromDirectory(externalDir, templateKey, lang);
            if (external.isPresent()) {
                return interpolate(templateKey, lang, external.get(), variables);
            }
        }

        // 2. Fallback no diretório externo sem sufixo de idioma (ex.: verify-email.html)
        Optional<RawTemplateBundle> unlocalizedExternal = tryLoadUnlocalizedFromDirectory(externalDir, templateKey);
        if (unlocalizedExternal.isPresent()) {
            String defaultLang = normalizeOrFallback(mailProps.getTemplates().getDefaultLanguage(), "en");
            return interpolate(templateKey, defaultLang, unlocalizedExternal.get(), variables);
        }

        // 3. Fallback nos templates padrão embutidos no classpath
        for (String lang : languageCandidates) {
            Optional<RawTemplateBundle> bundled = tryLoadFromClasspath(templateKey, lang);
            if (bundled.isPresent()) {
                return interpolate(templateKey, lang, bundled.get(), variables);
            }
        }

        throw new IllegalStateException(
                "No email template found for key '" + templateKey + "' (checked languages: " + languageCandidates + ")"
        );
    }

    private List<String> buildFallbackChain(String preferredLanguage) {
        Set<String> chain = new LinkedHashSet<>();
        addLanguageVariants(chain, preferredLanguage);
        addLanguageVariants(chain, mailProps.getTemplates().getDefaultLanguage());
        addLanguageVariants(chain, "en");
        return new ArrayList<>(chain);
    }

    private void addLanguageVariants(Set<String> chain, String rawTag) {
        if (rawTag == null || rawTag.isBlank()) {
            return;
        }
        String normalized = rawTag.trim().replace('_', '-');
        Locale locale = Locale.forLanguageTag(normalized);
        String canonicalTag = locale.toLanguageTag();
        if (!"und".equals(canonicalTag)) {
            chain.add(canonicalTag);
            int dashIdx = canonicalTag.indexOf('-');
            if (dashIdx > 0) {
                chain.add(canonicalTag.substring(0, dashIdx));
            }
        }
    }

    private String normalizeOrFallback(String rawTag, String fallback) {
        if (rawTag == null || rawTag.isBlank()) {
            return fallback;
        }
        String tag = Locale.forLanguageTag(rawTag.trim().replace('_', '-')).toLanguageTag();
        return "und".equals(tag) ? fallback : tag;
    }

    private Optional<RawTemplateBundle> tryLoadFromDirectory(Path dir, String key, String lang) {
        if (!Files.isDirectory(dir)) {
            return Optional.empty();
        }
        String prefix = key + "." + lang;
        String subject = readFileIfExists(dir.resolve(prefix + ".subject")).orElse(null);
        String html = readFileIfExists(dir.resolve(prefix + ".html")).orElse(null);
        String txt = readFileIfExists(dir.resolve(prefix + ".txt")).orElse(null);

        if (html == null && txt == null) {
            return Optional.empty();
        }
        return Optional.of(new RawTemplateBundle(subject, txt, html));
    }

    private Optional<RawTemplateBundle> tryLoadUnlocalizedFromDirectory(Path dir, String key) {
        if (!Files.isDirectory(dir)) {
            return Optional.empty();
        }
        String subject = readFileIfExists(dir.resolve(key + ".subject")).orElse(null);
        String html = readFileIfExists(dir.resolve(key + ".html")).orElse(null);
        String txt = readFileIfExists(dir.resolve(key + ".txt")).orElse(null);

        if (html == null && txt == null) {
            return Optional.empty();
        }
        return Optional.of(new RawTemplateBundle(subject, txt, html));
    }

    private Optional<RawTemplateBundle> tryLoadFromClasspath(String key, String lang) {
        String base = "mail-templates/" + key + "." + lang;
        String subject = readClasspathIfExists(base + ".subject").orElse(null);
        String html = readClasspathIfExists(base + ".html").orElse(null);
        String txt = readClasspathIfExists(base + ".txt").orElse(null);

        if (html == null && txt == null) {
            return Optional.empty();
        }
        return Optional.of(new RawTemplateBundle(subject, txt, html));
    }

    private Optional<String> readFileIfExists(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException ex) {
            log.warn("Failed to read mail template file '{}': {}", file, ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<String> readClasspathIfExists(String path) {
        ClassPathResource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            return Optional.empty();
        }
        try {
            return Optional.of(resource.getContentAsString(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            log.warn("Failed to read classpath mail template '{}': {}", path, ex.getMessage());
            return Optional.empty();
        }
    }

    private RenderedMailTemplate interpolate(
            String templateKey,
            String resolvedLang,
            RawTemplateBundle bundle,
            Map<String, Object> variables
    ) {
        Map<String, Object> safeVars = variables != null ? variables : Map.of();

        String rawSubject = bundle.subject() != null ? bundle.subject().trim() : templateKey;
        String renderedSubject = renderString(rawSubject, safeVars, false)
                .replaceAll("[\\r\\n]+", " ")
                .trim();

        String renderedTxt = bundle.txt() != null
                ? renderString(bundle.txt(), safeVars, false)
                : null;

        String renderedHtml = bundle.html() != null
                ? renderString(bundle.html(), safeVars, true)
                : null;

        return new RenderedMailTemplate(
                templateKey,
                resolvedLang,
                renderedSubject,
                renderedTxt,
                renderedHtml
        );
    }

    private String renderString(String template, Map<String, Object> vars, boolean htmlEscape) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            Object val = vars.get(key);
            String replacement = val == null ? "" : String.valueOf(val);
            if (htmlEscape && !key.endsWith("Html")) {
                replacement = escapeHtml(replacement);
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String escapeHtml(String input) {
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private record RawTemplateBundle(String subject, String txt, String html) {
    }
}