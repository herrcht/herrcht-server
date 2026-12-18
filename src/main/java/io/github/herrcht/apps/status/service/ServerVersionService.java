package io.github.herrcht.apps.status.service;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Getter
@Service
public class ServerVersionService {

    private static final String VERSION_RESOURCE = "version.txt";
    private static final String DEV_VERSION = "dev";

    private String version = DEV_VERSION;

    @PostConstruct
    void init() {
        ClassPathResource resource = new ClassPathResource(VERSION_RESOURCE);
        if (!resource.exists()) {
            log.info("Classpath resource '{}' not found. Defaulting server version to '{}'.", VERSION_RESOURCE, DEV_VERSION);
            this.version = DEV_VERSION;
            return;
        }

        try {
            String content = resource.getContentAsString(StandardCharsets.UTF_8).trim();
            this.version = content.isEmpty() ? DEV_VERSION : content;
            log.info("Loaded server version: {}", this.version);
        } catch (IOException e) {
            log.warn("Failed to read classpath resource '{}'. Falling back to '{}'.", VERSION_RESOURCE, DEV_VERSION, e);
            this.version = DEV_VERSION;
        }
    }
}