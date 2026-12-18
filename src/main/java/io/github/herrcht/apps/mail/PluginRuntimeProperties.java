package io.github.herrcht.apps.mail;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "herrcht.plugins")
public class PluginRuntimeProperties {
    private String dir = "./plugins";
}