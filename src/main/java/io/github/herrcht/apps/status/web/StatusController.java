package io.github.herrcht.apps.status.web;

import io.github.herrcht.apps.mail.MailDeliveryGateway;
import io.github.herrcht.apps.shared.config.ServerProperties;
import io.github.herrcht.apps.shared.startup.ServerReadinessService;
import io.github.herrcht.apps.status.domain.SupportedLanguage;
import io.github.herrcht.apps.status.service.ServerDocsService;
import io.github.herrcht.apps.status.service.ServerVersionService;
import io.github.herrcht.apps.status.web.dto.PingResponse;
import io.github.herrcht.apps.status.web.dto.ServerStatusResponse;
import io.github.herrcht.apps.status.web.dto.VersionResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StatusController {

    private final ServerProperties serverProperties;
    private final ServerDocsService docsService;
    private final ServerVersionService versionService;
    private final ServerReadinessService readinessService;
    private final MailDeliveryGateway mailDeliveryGateway;

    @GetMapping("/status")
    public ResponseEntity<ServerStatusResponse> getStatus(
            @RequestParam(required = false) String language) {
        String resolvedLanguage = SupportedLanguage.resolveCode(language);
        var links = serverProperties.getLinks();
        boolean online = readinessService.isReady();
        if (!online) {
            log.debug("Status endpoint queried while server startup sync is still in progress (online=false)");
        }
        var response = new ServerStatusResponse(
                serverProperties.getName(),
                online,
                serverProperties.isRegistrationEnabled(),
                new ServerStatusResponse.LinksDto(
                        links.getHomepageUrl(),
                        links.getTermsOfServiceUrl(),
                        links.getCodeOfConductUrl()
                ),
                new ServerStatusResponse.DocsDto(
                        docsService.getWelcome(resolvedLanguage),
                        docsService.getMotd(resolvedLanguage),
                        docsService.getRules(resolvedLanguage)
                ),
                mailDeliveryGateway.isMailEnabled()
        );
        return ResponseEntity.ok(response);
    }

    @GetMapping("/ping")
    public ResponseEntity<PingResponse> ping(@RequestParam(required = false) Long clientTimestamp) {
        Instant receivedAt = Instant.now();
        return ResponseEntity.ok(new PingResponse(clientTimestamp, receivedAt));
    }

    @GetMapping("/version")
    public VersionResponse getVersion() {
        return new VersionResponse(versionService.getVersion());
    }
}