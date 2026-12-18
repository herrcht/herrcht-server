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

    private static final Pattern SENSITIVE_QUERY_PARAM = Pattern.compile(
            "(?i)(token|access_token|refresh_token|session|session_id|password|secret|api_key)=([^&]*)"
    );

    private LogContextHelper() {
    }

    public static String resolveSessionRef(HttpServletRequest request) {
        try {
            HttpSession session = request.getSession(false);
            String rawId = (session != null) ? session.getId() : request.getHeader("X-Auth-Token");
            if (rawId == null || rawId.isBlank()) {
                return "none";
            }
            return "ses_" + sha256Prefix(rawId, 12);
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
        return SENSITIVE_QUERY_PARAM.matcher(cleaned).replaceAll("$1=REDACTED");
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