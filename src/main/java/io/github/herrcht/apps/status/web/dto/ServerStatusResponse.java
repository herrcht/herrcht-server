package io.github.herrcht.apps.status.web.dto;

import java.net.URI;

public record ServerStatusResponse(
        String serverName,
        boolean online,
        boolean registrationEnabled,
        LinksDto links,
        DocsDto docs,
        boolean mailEnabled
) {
    public record LinksDto(
            String homepageUrl,
            String termsOfServiceUrl,
            String codeOfConductUrl
    ) {
        public LinksDto {
            homepageUrl = sanitizeUrl(homepageUrl);
            termsOfServiceUrl = sanitizeUrl(termsOfServiceUrl);
            codeOfConductUrl = sanitizeUrl(codeOfConductUrl);
        }

        private static String sanitizeUrl(String rawUrl) {
            if (rawUrl == null || rawUrl.isBlank()) {
                return null;
            }
            String trimmed = rawUrl.trim();
            try {
                URI uri = URI.create(trimmed);
                String scheme = uri.getScheme();
                if (("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                        && uri.getHost() != null && !uri.getHost().isBlank()) {
                    return uri.toString();
                }
            } catch (IllegalArgumentException ignored) {
                // URL malformada retorna null
            }
            return null;
        }
    }

    public record DocsDto(
            String welcome,
            String motd,
            String rules
    ) {
    }
}