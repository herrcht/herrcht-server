package io.github.herrcht.apps.shared.logging;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

public final class LogContextHelper {

    public static final String MDC_CLIENT_IP = "client_ip";
    public static final String MDC_SESSION_REF = "session_ref";
    public static final String MDC_REQUEST_ID = "request_id";

    public static final String ATTR_SESSION_INVALID = "herrcht.session.invalid";
    public static final String ATTR_SESSION_REF_INPUT = "herrcht.session.ref.input";

    // TODO(0.5.0): Remover junto com o fallback de ?token= no handshake WebSocket.
    private static final Pattern SENSITIVE_QUERY_PARAM = Pattern.compile(
            "(?i)(token|access_token|refresh_token|session|session_id|password|secret|api_key)=([^&]*)"
    );

    private LogContextHelper() {
    }

    public static void markSessionInvalid(HttpServletRequest request) {
        if (request != null) {
            request.setAttribute(ATTR_SESSION_INVALID, Boolean.TRUE);
        }
    }

    public static boolean isSessionInvalid(HttpServletRequest request) {
        return request != null && Boolean.TRUE.equals(request.getAttribute(ATTR_SESSION_INVALID));
    }

    public static String resolveSessionRef(HttpServletRequest request) {
        boolean invalid = isSessionInvalid(request);
        try {
            HttpSession session = request.getSession(false);
            String rawId = (session != null) ? session.getId() : request.getHeader("X-Auth-Token");
            if (rawId == null || rawId.isBlank()) {
                Object inputRef = request.getAttribute(ATTR_SESSION_REF_INPUT);
                if (invalid && inputRef instanceof String s && !s.isBlank() && !"none".equals(s)) {
                    return s.endsWith(":invalid") ? s : s + ":invalid";
                }
                return invalid ? "invalid" : "none";
            }
            String ref = "ses_" + sha256Prefix(rawId, 12);
            return invalid ? ref + ":invalid" : ref;
        } catch (RuntimeException ex) {
            return "invalid";
        }
    }

    public static String tokenizeUserId(String userId) {
        if (userId == null || userId.isBlank() || "anonymousUser".equalsIgnoreCase(userId)) {
            return "none";
        }
        return "usr_" + sha256Prefix(userId, 12);
    }

    public static String sanitizeForLog(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replaceAll("\\p{Cntrl}", " ");
        return redactLegacyQueryTokens(cleaned);
    }

    /**
     * Mitigação temporária (0.4.x): mascara tokens em query strings/URLs de log.
     * Remover na 0.5.0 quando o WebSocket migrar para ticket efêmero.
     */
    public static String redactLegacyQueryTokens(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return SENSITIVE_QUERY_PARAM.matcher(value).replaceAll("$1=REDACTED");
    }

    public static String sanitizeToken(String value) {
        return value == null ? "" : value.replaceAll("[\\p{Cntrl}\\s]", "");
    }

    private static String sha256Prefix(String input, int hexChars) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, Math.min(hexChars, 64));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}