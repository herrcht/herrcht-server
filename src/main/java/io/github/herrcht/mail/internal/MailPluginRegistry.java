package io.github.herrcht.mail.internal;

import io.github.herrcht.mail.MailDeliveryGateway;
import io.github.herrcht.mail.MailModuleProperties;
import io.github.herrcht.mail.PluginRuntimeProperties;
import io.github.herrcht.mail.sdk.MailDeliveryException;
import io.github.herrcht.mail.sdk.MailDeliveryResult;
import io.github.herrcht.mail.sdk.MailProvider;
import io.github.herrcht.mail.sdk.MailProviderConfig;
import io.github.herrcht.mail.sdk.MailProviderHealth;
import io.github.herrcht.mail.sdk.OutboundEmail;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.stream.Stream;

@Slf4j
@Service
@EnableConfigurationProperties({MailModuleProperties.class, PluginRuntimeProperties.class})
public class MailPluginRegistry implements MailDeliveryGateway {

    private final MailModuleProperties mailProps;
    private final PluginRuntimeProperties pluginProps;

    private final Map<String, MailProvider> discoveredProviders = new LinkedHashMap<>();
    private final List<URLClassLoader> pluginClassLoaders = new ArrayList<>();
    private MailProvider activeProvider;

    public MailPluginRegistry(
            MailModuleProperties mailProps,
            PluginRuntimeProperties pluginProps
    ) {
        this.mailProps = mailProps;
        this.pluginProps = pluginProps;
    }

    @PostConstruct
    public void initialize() throws MailDeliveryException {
        registerBuiltInProviders();
        loadExternalPlugins();

        String requestedId = normalizeProviderId(mailProps.getProvider());
        MailProvider selected = discoveredProviders.get(requestedId);
        if (selected == null) {
            throw new IllegalStateException(
                    "Configured mail provider '" + requestedId + "' was not found. " +
                            "Available providers: " + discoveredProviders.keySet()
            );
        }

        MailProviderConfig providerConfig = buildConfigForProvider(requestedId);
        selected.initialize(providerConfig);
        this.activeProvider = selected;

        log.info(
                "Initialized mail subsystem with provider '{}' (enabled={}, availableProviders={})",
                activeProvider.providerId(),
                activeProvider.isEnabled(),
                discoveredProviders.keySet()
        );
    }

    private void registerBuiltInProviders() {
        NoopMailProvider noop = new NoopMailProvider();
        discoveredProviders.put(noop.providerId(), noop);

        SmtpMailProvider smtp = new SmtpMailProvider();
        discoveredProviders.put(smtp.providerId(), smtp);
    }

    private void loadExternalPlugins() {
        Path pluginsDir = Path.of(pluginProps.getDir()).toAbsolutePath().normalize();
        if (!Files.exists(pluginsDir) || !Files.isDirectory(pluginsDir)) {
            log.debug("Plugins directory '{}' does not exist; skipping external mail plugin scan", pluginsDir);
            return;
        }

        List<Path> jarFiles;
        try (Stream<Path> stream = Files.list(pluginsDir)) {
            jarFiles = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted()
                    .toList();
        } catch (IOException ex) {
            log.warn("Failed to list plugin JARs in '{}': {}", pluginsDir, ex.getMessage());
            return;
        }

        if (jarFiles.isEmpty()) {
            return;
        }

        ClassLoader parentLoader = MailProvider.class.getClassLoader();
        for (Path jar : jarFiles) {
            try {
                URL jarUrl = jar.toUri().toURL();
                URLClassLoader pluginLoader = new URLClassLoader(new URL[]{jarUrl}, parentLoader);
                ServiceLoader<MailProvider> loader = ServiceLoader.load(MailProvider.class, pluginLoader);

                boolean loadedAnyFromJar = false;
                for (MailProvider provider : loader) {
                    String id = normalizeProviderId(provider.providerId());
                    if (NoopMailProvider.ID.equals(id) || SmtpMailProvider.ID.equals(id)) {
                        log.warn("Ignoring plugin '{}' from '{}' because providerId '{}' is reserved",
                                provider.getClass().getName(), jar.getFileName(), id);
                        continue;
                    }
                    if (discoveredProviders.containsKey(id)) {
                        log.warn("Duplicate mail providerId '{}' found in '{}'; keeping previously registered provider",
                                id, jar.getFileName());
                        continue;
                    }
                    discoveredProviders.put(id, provider);
                    loadedAnyFromJar = true;
                    log.info("Loaded external MailProvider '{}' ({}) from '{}'",
                            id, provider.getClass().getName(), jar.getFileName());
                }

                if (loadedAnyFromJar) {
                    pluginClassLoaders.add(pluginLoader);
                } else {
                    pluginLoader.close();
                }
            } catch (Exception ex) {
                log.error("Failed to load plugin JAR '{}': {}", jar.getFileName(), ex.getMessage(), ex);
            }
        }
    }

    private MailProviderConfig buildConfigForProvider(String providerId) {
        Map<String, String> specificProps = new LinkedHashMap<>();

        if (SmtpMailProvider.ID.equals(providerId)) {
            MailModuleProperties.SmtpProperties smtp = mailProps.getSmtp();
            if (smtp.getHost() != null) specificProps.put("host", smtp.getHost());
            specificProps.put("port", Integer.toString(smtp.getPort()));
            if (smtp.getUsername() != null) specificProps.put("username", smtp.getUsername());
            if (smtp.getPassword() != null) specificProps.put("password", smtp.getPassword());
            specificProps.put("auth", Boolean.toString(smtp.isAuth()));
            specificProps.put("starttls", Boolean.toString(smtp.isStarttls()));
            specificProps.put("ssl", Boolean.toString(smtp.isSsl()));
            specificProps.put("connectionTimeoutMs", Integer.toString(smtp.getConnectionTimeoutMs()));
            specificProps.put("timeoutMs", Integer.toString(smtp.getTimeoutMs()));
        }

        Map<String, String> externalMap = mailProps.getProviders().get(providerId);
        if (externalMap != null) {
            specificProps.putAll(externalMap);
        }

        return new MailProviderConfig(
                mailProps.getFromAddress(),
                mailProps.getFromName(),
                mailProps.getReplyTo(),
                Collections.unmodifiableMap(specificProps)
        );
    }

    private String normalizeProviderId(String raw) {
        if (raw == null || raw.isBlank() || "none".equalsIgnoreCase(raw.trim())) {
            return NoopMailProvider.ID;
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean isMailEnabled() {
        return activeProvider != null && activeProvider.isEnabled();
    }

    @Override
    public String activeProviderId() {
        return activeProvider != null ? activeProvider.providerId() : NoopMailProvider.ID;
    }

    @Override
    public MailProviderHealth checkHealth() {
        if (activeProvider == null) {
            return MailProviderHealth.unhealthy(NoopMailProvider.ID, "Mail subsystem not initialized");
        }
        return activeProvider.healthCheck();
    }

    @Override
    public MailDeliveryResult deliver(OutboundEmail email) throws MailDeliveryException {
        if (activeProvider == null) {
            throw MailDeliveryException.permanent("Mail subsystem is not initialized");
        }
        return activeProvider.send(email);
    }

    @PreDestroy
    public void shutdown() {
        if (activeProvider != null) {
            try {
                activeProvider.close();
            } catch (Exception ex) {
                log.warn("Error closing active MailProvider '{}': {}", activeProvider.providerId(), ex.getMessage());
            }
        }
        for (URLClassLoader loader : pluginClassLoaders) {
            try {
                loader.close();
            } catch (IOException ex) {
                log.warn("Error closing plugin classloader: {}", ex.getMessage());
            }
        }
    }
}