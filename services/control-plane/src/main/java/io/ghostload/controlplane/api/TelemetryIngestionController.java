package io.ghostload.controlplane.api;

import com.fasterxml.jackson.databind.JsonNode;
import io.ghostload.contracts.v1.LifecycleBatchV1;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.service.TelemetryIngestionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/telemetry")
public class TelemetryIngestionController {

    private final TelemetryIngestionService ingestionService;

    public TelemetryIngestionController(TelemetryIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping("/ping")
    public Map<String, Object> ping(@AuthenticationPrincipal IngestionPrincipal principal) {
        return Map.of(
                "status", "CONNECTED",
                "organizationId", principal.organizationId(),
                "projectId", principal.projectId(),
                "environmentId", principal.environmentId(),
                "keyPrefix", principal.keyPrefix(),
                "serverTime", Instant.now().toString()
        );
    }

    @PostMapping("/lifecycle")
    public TelemetryIngestionService.IngestionAck ingestLifecycle(
            @AuthenticationPrincipal IngestionPrincipal principal,
            @RequestBody LifecycleBatchV1 batch) {
        return ingestionService.ingestLifecycleBatch(principal, batch);
    }

    @PostMapping("/otlp/v1/traces")
    public Map<String, Object> ingestOtlpTraces(
            @AuthenticationPrincipal IngestionPrincipal principal,
            @RequestBody JsonNode otlpPayload) {
        TelemetryIngestionService.IngestionAck ack = ingestionService.ingestOtlpTracesJson(principal, otlpPayload);
        return Map.of(
                "partialSuccess", Map.of(),
                "ghostloadAck", ack
        );
    }
}
