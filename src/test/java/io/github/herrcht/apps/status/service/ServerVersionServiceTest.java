package io.github.herrcht.apps.status.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ServerVersionServiceTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Should default to 'dev' when version.txt does not exist in classpath")
    void shouldDefaultToDevWhenVersionFileMissing() throws Exception {
        var service = initWithClasspathDir(tempDir);

        assertThat(service.getVersion()).isEqualTo("dev");
    }

    @Test
    @DisplayName("Should load and trim version from version.txt when present in classpath")
    void shouldLoadTrimmedVersionFromClasspath() throws Exception {
        Files.writeString(tempDir.resolve("version.txt"), "  0.3.0\n", StandardCharsets.UTF_8);

        var service = initWithClasspathDir(tempDir);

        assertThat(service.getVersion()).isEqualTo("0.3.0");
    }

    @Test
    @DisplayName("Should fallback to 'dev' when version.txt is blank")
    void shouldFallbackToDevWhenVersionFileIsBlank() throws Exception {
        Files.writeString(tempDir.resolve("version.txt"), "   \n\t  ", StandardCharsets.UTF_8);

        var service = initWithClasspathDir(tempDir);

        assertThat(service.getVersion()).isEqualTo("dev");
    }

    private ServerVersionService initWithClasspathDir(Path dir) throws Exception {
        ClassLoader originalCl = Thread.currentThread().getContextClassLoader();
        try (URLClassLoader customCl = new URLClassLoader(new URL[]{dir.toUri().toURL()}, null)) {
            Thread.currentThread().setContextClassLoader(customCl);
            var service = new ServerVersionService();
            service.init();
            return service;
        } finally {
            Thread.currentThread().setContextClassLoader(originalCl);
        }
    }
}