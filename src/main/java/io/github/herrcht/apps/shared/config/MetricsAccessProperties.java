package io.github.herrcht.apps.shared.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.util.matcher.IpAddressMatcher;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Configuration
@ConfigurationProperties(prefix = "herrcht.metrics.prometheus")
@Getter
@Setter
public class MetricsAccessProperties {

    private static final List<String> DEFAULT_ALLOWED_CIDRS = List.of(
            "127.0.0.0/8",
            "::1/128",
            "10.0.0.0/8",
            "172.16.0.0/12",
            "192.168.0.0/16",
            "fc00::/7"
    );

    /**
     * Se false, não libera GET /actuator/prometheus no SecurityFilterChain
     * (cai na regra padrão do Spring Security, ex.: 401/403).
     */
    private boolean enabled = true;

    /**
     * Faixas (CIDR) ou IPs permitidos para scraping interno do Prometheus.
     */
    private List<String> allowedCidrs = new ArrayList<>(DEFAULT_ALLOWED_CIDRS);

    private transient List<IpAddressMatcher> compiledMatchers = List.of();

    @PostConstruct
    public void sanitizeAndValidate() {
        List<String> sanitized = new ArrayList<>();
        List<IpAddressMatcher> matchers = new ArrayList<>();

        if (allowedCidrs != null) {
            Set<String> seen = new LinkedHashSet<>();
            for (String raw : allowedCidrs) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String normalized = normalizeCidrOrIp(raw.trim());
                if (normalized == null) {
                    log.warn("Invalid herrcht.metrics.prometheus.allowed-cidrs entry ignored: '{}'", raw);
                    continue;
                }
                if (isGlobalWildcard(normalized)) {
                    log.warn("Unsafe global wildcard '{}' in herrcht.metrics.prometheus.allowed-cidrs ignored.", normalized);
                    continue;
                }
                if (seen.add(normalized)) {
                    IpAddressMatcher matcher = tryCreateMatcher(normalized);
                    if (matcher != null) {
                        sanitized.add(normalized);
                        matchers.add(matcher);
                    } else {
                        log.warn("Could not compile IpAddressMatcher for '{}', ignoring entry.", normalized);
                    }
                }
            }
        }

        if (sanitized.isEmpty() && enabled) {
            log.warn(
                    "No valid herrcht.metrics.prometheus.allowed-cidrs configured; falling back to private/ULA defaults."
            );
            for (String def : DEFAULT_ALLOWED_CIDRS) {
                IpAddressMatcher matcher = tryCreateMatcher(def);
                if (matcher != null) {
                    sanitized.add(def);
                    matchers.add(matcher);
                }
            }
        }

        this.allowedCidrs = List.copyOf(sanitized);
        this.compiledMatchers = List.copyOf(matchers);
    }

    public boolean isIpAllowed(String remoteAddr) {
        if (!enabled || remoteAddr == null || remoteAddr.isBlank()) {
            return false;
        }
        String cleanIp = stripZoneId(remoteAddr.trim());
        for (IpAddressMatcher matcher : compiledMatchers) {
            if (matcher.matches(cleanIp)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeCidrOrIp(String entry) {
        String candidate = entry;
        String prefixPart = null;

        int slashIdx = entry.indexOf('/');
        if (slashIdx >= 0) {
            candidate = entry.substring(0, slashIdx).trim();
            prefixPart = entry.substring(slashIdx + 1).trim();
            if (prefixPart.isEmpty()) {
                return null;
            }
        }

        candidate = stripZoneId(candidate);
        InetAddress addr;
        try {
            addr = InetAddress.getByName(candidate);
        } catch (UnknownHostException ex) {
            return null;
        }

        byte[] bytes = addr.getAddress();
        int maxMask = bytes.length * 8;

        int mask;
        if (prefixPart == null) {
            mask = maxMask;
        } else {
            try {
                mask = Integer.parseInt(prefixPart);
            } catch (NumberFormatException ex) {
                return null;
            }
            if (mask < 0 || mask > maxMask) {
                return null;
            }
        }

        String hostAddress = addr.getHostAddress();
        return hostAddress + "/" + mask;
    }

    private static boolean isGlobalWildcard(String normalized) {
        return "0.0.0.0/0".equals(normalized) || "0:0:0:0:0:0:0:0/0".equals(normalized) || "::/0".equals(normalized);
    }

    private static String stripZoneId(String ip) {
        int pct = ip.indexOf('%');
        return pct >= 0 ? ip.substring(0, pct) : ip;
    }

    private static IpAddressMatcher tryCreateMatcher(String cidr) {
        try {
            return new IpAddressMatcher(cidr);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}