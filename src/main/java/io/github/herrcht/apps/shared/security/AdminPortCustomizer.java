package io.github.herrcht.apps.shared.security;

import io.github.herrcht.apps.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.Connector;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminPortCustomizer implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    private final ServerProperties serverProperties;

    @Override
    public void customize(TomcatServletWebServerFactory factory) {
        ServerProperties.AdminShell shell = serverProperties.getAdminShell();
        if (!shell.isEnabled() || shell.getPort() <= 0) {
            return;
        }

        Connector adminConnector = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
        adminConnector.setScheme("http");
        adminConnector.setPort(shell.getPort());
        try {
            String resolvedAddress = InetAddress.getByName(shell.getBindAddress()).getHostAddress();
            adminConnector.setProperty("address", resolvedAddress);
            log.info("Security audit [ADMIN_SHELL_CONNECTOR_BOUND]: address={}, port={}", resolvedAddress, shell.getPort());
        } catch (UnknownHostException ex) {
            throw new IllegalStateException("Invalid herrcht.server.admin-shell.bind-address: " + shell.getBindAddress(), ex);
        }

        factory.addAdditionalConnectors(adminConnector);
    }
}