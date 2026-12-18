
package io.github.herrcht.apps.iam.shell;

import io.github.herrcht.apps.shared.config.ServerProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminTokenManager {

    private static final String TOKEN_PREFIX = "hcht_adm_";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ServerProperties serverProperties;
    private volatile String activeToken;

    public static String loadOrGenerateToken(Path tokenPath) throws IOException {
        if (Files.exists(tokenPath)) {
            String existing = Files.readString(tokenPath, StandardCharsets.UTF_8).trim();
            if (!existing.isBlank()) {
                return existing;
            }
        }

        Path parent = tokenPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String generated = TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        Files.writeString(
                tokenPath,
                generated + System.lineSeparator(),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING
        );
        restrictPosixPermissions(tokenPath);
        return generated;
    }

    public static Optional<String> readTokenFromDisk(Path tokenPath) {
        try {
            if (Files.exists(tokenPath)) {
                String content = Files.readString(tokenPath, StandardCharsets.UTF_8).trim();
                if (!content.isBlank()) {
                    return Optional.of(content);
                }
            }
        } catch (IOException ignored) {
        }
        return Optional.empty();
    }

    private static void restrictPosixPermissions(Path path) {
        try {
            Set<PosixFilePermission> ownerOnly = EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE
            );
            Files.setPosixFilePermissions(path, ownerOnly);
        } catch (UnsupportedOperationException | IOException ignored) {
            // Sistemas de arquivos não-POSIX (ex.: Windows) ignoram silenciosamente
        }
    }

    @PostConstruct
    public void initializeOnStartup() {
        if (!serverProperties.getAdminShell().isEnabled()) {
            return;
        }
        try {
            this.activeToken = loadOrGenerateToken(Path.of(serverProperties.getAdminShell().getTokenFile()));
            log.info(
                    "Shell audit [ADMIN_SHELL_READY]: bindAddress={}, port={}, tokenFile={}",
                    serverProperties.getAdminShell().getBindAddress(),
                    serverProperties.getAdminShell().getPort(),
                    serverProperties.getAdminShell().getTokenFile()
            );
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to initialize Admin Shell token file", ex);
        }
    }

    public boolean isValidToken(String candidateToken) {
        String expected = this.activeToken;
        if (expected == null || expected.isBlank() || candidateToken == null || candidateToken.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                candidateToken.trim().getBytes(StandardCharsets.UTF_8)
        );
    }
}