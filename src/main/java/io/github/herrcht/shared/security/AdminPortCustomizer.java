package io.github.herrcht.shared.security;

import io.github.herrcht.shared.config.ServerProperties;
import lombok.RequiredArgsConstructor;
import org.apache.catalina.connector.Connector;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;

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
            adminConnector.setProperty("address", InetAddress.getByName(shell.getBindAddress()).getHostAddress());
        } catch (UnknownHostException ex) {
            throw new IllegalStateException("Invalid herrcht.server.admin-shell.bind-address: " + shell.getBindAddress(), ex);
        }

        factory.addAdditionalConnectors(adminConnector);
    }
}