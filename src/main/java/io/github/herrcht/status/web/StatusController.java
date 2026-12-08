package io.github.herrcht.status.web;

import io.github.herrcht.shared.config.ServerProperties;
import io.github.herrcht.status.service.ServerDocsService;
import io.github.herrcht.status.service.ServerVersionService;
import io.github.herrcht.status.web.dto.PingResponse;
import io.github.herrcht.status.web.dto.ServerStatusResponse;
import io.github.herrcht.status.web.dto.VersionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StatusController {

    private final ServerProperties serverProperties;
    private final ServerDocsService docsService;
    private final ServerVersionService versionService;

    @GetMapping("/status")
    public ResponseEntity<ServerStatusResponse> getStatus() {
        var links = serverProperties.getLinks();
        var response = new ServerStatusResponse(
                serverProperties.getName(),
                true,
                serverProperties.isRegistrationEnabled(),
                new ServerStatusResponse.LinksDto(
                        links.getHomepageUrl(),
                        links.getTermsOfServiceUrl(),
                        links.getCodeOfConductUrl()
                ),
                new ServerStatusResponse.DocsDto(
                        docsService.getWelcome(),
                        docsService.getMotd(),
                        docsService.getRules()
                )
        );
        return ResponseEntity.ok(response);
    }

    @GetMapping("/ping")
    public ResponseEntity<PingResponse> ping(@RequestParam(required = false) Long clientTimestamp) {
        // Marca o timestamp exato no recebimento da requisição para o cliente calcular o RTT
        Instant receivedAt = Instant.now();
        return ResponseEntity.ok(new PingResponse(clientTimestamp, receivedAt));
    }

    @GetMapping("/version")
    public VersionResponse getVersion() {
        return new VersionResponse(versionService.getVersion());
    }
}