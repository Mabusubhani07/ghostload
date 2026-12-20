package io.ghostload.controlplane.api;

import com.fasterxml.jackson.databind.JsonNode;
import io.ghostload.contracts.v1.LifecycleBatchV1;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.service.AsyncTelemetryProcessor;
import io.ghostload.controlplane.service.TelemetryIngestionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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
    private final AsyncTelemetryProcessor asyncProcessor;

    public TelemetryIngestionController(TelemetryIngestionService ingestionService,
                                        AsyncTelemetryProcessor asyncProcessor) {
        this.ingestionService = ingestionService;
        this.asyncProcessor = asyncProcessor;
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

    /**
     * High-throughput asynchronous ingestion endpoint backed by a bounded queue with backpressure shedding.
     */
    @PostMapping("/lifecycle/async")
    public ResponseEntity<Map<String, Object>> ingestLifecycleAsync(
            @AuthenticationPrincipal IngestionPrincipal principal,
            @RequestBody LifecycleBatchV1 batch) {
        int count = (batch != null && batch.events() != null) ? batch.events().size() : 0;
        boolean queued = asyncProcessor.enqueue(principal, batch);
        if (!queued) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("status", "LOAD_SHED", "accepted", 0, "stats", asyncProcessor.stats()));
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(Map.of("status", "QUEUED", "queuedEvents", count));
    }

    @GetMapping("/stats")
    public Map<String, Object> ingestionStats() {
        return asyncProcessor.stats();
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
