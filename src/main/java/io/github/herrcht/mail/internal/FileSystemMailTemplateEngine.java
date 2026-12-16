package io.github.herrcht.mail.internal;

import io.github.herrcht.mail.MailModuleProperties;
import io.github.herrcht.mail.MailTemplateService;
import io.github.herrcht.mail.RenderedMailTemplate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileSystemMailTemplateEngine implements MailTemplateService {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*}}");
    private static final Pattern SAFE_KEY_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]+$");

    private final MailModuleProperties mailProps;
    private final PathMatchingResourcePatternResolver resourceResolver = new PathMatchingResourcePatternResolver();

    @Override
    public RenderedMailTemplate render(
            String templateKey,
            String preferredLanguage,
            Map<String, Object> variables
    ) {
        if (templateKey == null || !SAFE_KEY_PATTERN.matcher(templateKey).matches()) {
            throw new IllegalArgumentException("Invalid mail template key: " + templateKey);
        }

        Path externalDir = Path.of(mailProps.getTemplates().getDir()).toAbsolutePath().normalize();
        List<String> requestedPreferences = buildRequestedPreferences(preferredLanguage);

        // 1. Busca no diretório externo: para cada preferência de idioma, tenta tag exata -> base -> qualquer região do mesmo idioma base
        for (String pref : requestedPreferences) {
            for (String candidateLang : expandCandidatesWithSiblings(pref, listExternalLanguagesForKey(externalDir, templateKey))) {
                Optional<RawTemplateBundle> external = tryLoadFromDirectory(externalDir, templateKey, candidateLang);
                if (external.isPresent()) {
                    return interpolate(templateKey, candidateLang, external.get(), variables);
                }
            }
        }

        // 2. Fallback no diretório externo sem sufixo de idioma (ex.: verify-email.html)
        Optional<RawTemplateBundle> unlocalizedExternal = tryLoadUnlocalizedFromDirectory(externalDir, templateKey);
        if (unlocalizedExternal.isPresent()) {
            String defaultLang = normalizeOrFallback(mailProps.getTemplates().getDefaultLanguage(), "en");
            return interpolate(templateKey, defaultLang, unlocalizedExternal.get(), variables);
        }

        // 3. Fallback nos templates padrão embutidos no classpath (mesma regra: exata -> base -> variante regional do mesmo idioma)
        Set<String> bundledLanguages = listClasspathLanguagesForKey(templateKey);
        for (String pref : requestedPreferences) {
            for (String candidateLang : expandCandidatesWithSiblings(pref, bundledLanguages)) {
                Optional<RawTemplateBundle> bundled = tryLoadFromClasspath(templateKey, candidateLang);
                if (bundled.isPresent()) {
                    return interpolate(templateKey, candidateLang, bundled.get(), variables);
                }
            }
        }

        throw new IllegalStateException(
                "No email template found for key '" + templateKey + "' (checked preferences: " + requestedPreferences + ")"
        );
    }

    private List<String> buildRequestedPreferences(String preferredLanguage) {
        Set<String> prefs = new LinkedHashSet<>();
        addCanonicalTag(prefs, preferredLanguage);
        addCanonicalTag(prefs, mailProps.getTemplates().getDefaultLanguage());
        addCanonicalTag(prefs, "en");
        return new ArrayList<>(prefs);
    }

    private void addCanonicalTag(Set<String> target, String rawTag) {
        if (rawTag == null || rawTag.isBlank()) {
            return;
        }
        String normalized = rawTag.trim().replace('_', '-');
        String canonicalTag = Locale.forLanguageTag(normalized).toLanguageTag();
        if (!"und".equals(canonicalTag)) {
            target.add(canonicalTag);
        }
    }

    /**
     * Expande uma tag preferida na seguinte ordem de prioridade:
     * 1. Tag exata (ex.: "pt-PT" ou "pt")
     * 2. Idioma base sem região (ex.: "pt")
     * 3. Qualquer variante regional existente do mesmo idioma base (ex.: "pt-BR"), antes de pular para outro idioma.
     */
    private List<String> expandCandidatesWithSiblings(String canonicalTag, Set<String> availableLanguages) {
        Set<String> expanded = new LinkedHashSet<>();
        expanded.add(canonicalTag);

        int dashIdx = canonicalTag.indexOf('-');
        String baseLanguage = dashIdx > 0 ? canonicalTag.substring(0, dashIdx) : canonicalTag;
        expanded.add(baseLanguage);

        String siblingPrefix = baseLanguage.toLowerCase(Locale.ROOT) + "-";
        availableLanguages.stream()
                .filter(lang -> lang.toLowerCase(Locale.ROOT).startsWith(siblingPrefix))
                .sorted(Comparator.naturalOrder())
                .forEach(expanded::add);

        return new ArrayList<>(expanded);
    }

    private Set<String> listExternalLanguagesForKey(Path dir, String key) {
        if (!Files.isDirectory(dir)) {
            return Set.of();
        }
        String prefix = key + ".";
        Set<String> languages = new LinkedHashSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(name -> name.startsWith(prefix))
                    .forEach(name -> extractLanguageFromFilename(name, prefix).ifPresent(languages::add));
        } catch (IOException ex) {
            log.warn("Failed to list external mail templates in '{}': {}", dir, ex.getMessage());
        }
        return languages;
    }

    private Set<String> listClasspathLanguagesForKey(String key) {
        String prefix = key + ".";
        Set<String> languages = new LinkedHashSet<>();
        try {
            Resource[] resources = resourceResolver.getResources("classpath*:mail-templates/" + key + ".*.*");
            for (Resource resource : resources) {
                String filename = resource.getFilename();
                if (filename != null && filename.startsWith(prefix)) {
                    extractLanguageFromFilename(filename, prefix).ifPresent(languages::add);
                }
            }
        } catch (IOException ex) {
            log.warn("Failed to scan classpath mail templates for key '{}': {}", key, ex.getMessage());
        }
        return languages;
    }

    private Optional<String> extractLanguageFromFilename(String filename, String prefix) {
        String remainder = filename.substring(prefix.length());
        int extDot = remainder.lastIndexOf('.');
        if (extDot <= 0) {
            return Optional.empty();
        }
        String ext = remainder.substring(extDot + 1);
        if (!ext.equals("html") && !ext.equals("txt")) {
            return Optional.empty();
        }
        String langPart = remainder.substring(0, extDot);
        String canonical = Locale.forLanguageTag(langPart.replace('_', '-')).toLanguageTag();
        return "und".equals(canonical) ? Optional.empty() : Optional.of(canonical);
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