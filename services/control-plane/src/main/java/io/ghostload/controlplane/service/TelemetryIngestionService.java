package io.ghostload.controlplane.service;

import com.fasterxml.jackson.databind.JsonNode;
import io.ghostload.contracts.v1.LifecycleBatchV1;
import io.ghostload.contracts.v1.LifecycleEventV1;
import io.ghostload.contracts.v1.TelemetrySpanV1;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.domain.MonitoredServiceEntity;
import io.ghostload.controlplane.repository.MonitoredServiceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class TelemetryIngestionService {

    private final ComputationLineageEngine lineageEngine;
    private final MonitoredServiceRepository serviceRepository;

    public TelemetryIngestionService(ComputationLineageEngine lineageEngine,
                                     MonitoredServiceRepository serviceRepository) {
        this.lineageEngine = lineageEngine;
        this.serviceRepository = serviceRepository;
    }

    public record IngestionAck(int accepted, int deduplicated, long clientDroppedReported) {}

    @Transactional
    public IngestionAck ingestLifecycleBatch(IngestionPrincipal principal, LifecycleBatchV1 batch) {
        int accepted = 0;
        int deduplicated = 0;
        if (batch.events() == null) {
            return new IngestionAck(0, 0, batch.droppedEventsSinceLastBatch());
        }
        for (LifecycleEventV1 event : batch.events()) {
            if (event == null || event.eventId() == null || event.operationId() == null || event.eventType() == null) {
                continue;
            }
            touchService(principal, event.serviceName(), batch.sdkName(), batch.sdkVersion(),
                    event.eventType().name().equals("OPERATION_STARTED"));
            boolean inserted = lineageEngine.processLifecycleEvent(principal, event);
            if (inserted) accepted++;
            else deduplicated++;
        }
        return new IngestionAck(accepted, deduplicated, batch.droppedEventsSinceLastBatch());
    }

    /**
     * Parses standard OTLP/HTTP JSON ExportTraceServiceRequest payloads.
     */
    @Transactional
    public IngestionAck ingestOtlpTracesJson(IngestionPrincipal principal, JsonNode root) {
        int accepted = 0;
        int deduplicated = 0;
        JsonNode resourceSpans = root.path("resourceSpans");
        if (!resourceSpans.isArray()) {
            return new IngestionAck(0, 0, 0L);
        }

        for (JsonNode rs : resourceSpans) {
            Map<String, String> resourceAttrs = extractOtlpAttributes(rs.path("resource").path("attributes"));
            String serviceName = resourceAttrs.getOrDefault("service.name", "unknown-otlp-service");
            String sdkName = resourceAttrs.getOrDefault("telemetry.sdk.name", "opentelemetry");
            String sdkVersion = resourceAttrs.getOrDefault("telemetry.sdk.version", "otlp-http");

            JsonNode scopeSpans = rs.path("scopeSpans");
            if (!scopeSpans.isArray()) continue;

            for (JsonNode ss : scopeSpans) {
                JsonNode spans = ss.path("spans");
                if (!spans.isArray()) continue;

                for (JsonNode sp : spans) {
                    String traceId = sp.path("traceId").asText("");
                    String spanId = sp.path("spanId").asText("");
                    if (traceId.isBlank() || spanId.isBlank()) continue;

                    String parentSpanId = sp.path("parentSpanId").asText(null);
                    if (parentSpanId != null && parentSpanId.isBlank()) parentSpanId = null;

                    String spanName = sp.path("name").asText("unnamed-span");
                    String spanKind = mapOtlpKind(sp.path("kind"));
                    Map<String, String> spanAttrs = extractOtlpAttributes(sp.path("attributes"));
                    String operationId = spanAttrs.get("ghostload.operation_id");

                    long startNanos = sp.path("startTimeUnixNano").asLong(0L);
                    long endNanos = sp.path("endTimeUnixNano").asLong(startNanos);
                    Instant start = startNanos > 0 ? Instant.ofEpochSecond(0, startNanos) : Instant.now();
                    Instant end = endNanos >= startNanos && endNanos > 0 ? Instant.ofEpochSecond(0, endNanos) : start;
                    long durationMs = Math.max(0L, (endNanos - startNanos) / 1_000_000L);

                    JsonNode status = sp.path("status");
                    String statusCode = mapOtlpStatusCode(status.path("code"));
                    String statusMessage = status.path("message").asText(null);

                    touchService(principal, serviceName, sdkName, sdkVersion, false);

                    TelemetrySpanV1 normalized = new TelemetrySpanV1(
                            spanId, parentSpanId, traceId, operationId, serviceName,
                            spanName, spanKind, statusCode, statusMessage,
                            start, end, durationMs, spanAttrs
                    );

                    boolean inserted = lineageEngine.processTelemetrySpan(principal, normalized);
                    if (inserted) accepted++;
                    else deduplicated++;
                }
            }
        }
        return new IngestionAck(accepted, deduplicated, 0L);
    }

    private void touchService(IngestionPrincipal principal, String serviceName, String sdkName, String sdkVersion, boolean incrementOps) {
        String name = (serviceName == null || serviceName.isBlank()) ? "unknown-service" : serviceName;
        Instant now = Instant.now();
        MonitoredServiceEntity svc = serviceRepository
                .findByEnvironmentIdAndServiceName(principal.environmentId(), name)
                .orElseGet(() -> new MonitoredServiceEntity(
                        UUID.randomUUID().toString(),
                        principal.organizationId(),
                        principal.projectId(),
                        principal.environmentId(),
                        name, sdkName, sdkVersion, now));
        svc.setLastSeenAt(now);
        if (sdkName != null && !sdkName.isBlank()) svc.setSdkName(sdkName);
        if (sdkVersion != null && !sdkVersion.isBlank()) svc.setSdkVersion(sdkVersion);
        if (incrementOps) svc.incrementOperations();
        serviceRepository.save(svc);
    }

    private Map<String, String> extractOtlpAttributes(JsonNode attrsNode) {
        Map<String, String> map = new LinkedHashMap<>();
        if (attrsNode == null || !attrsNode.isArray()) return map;
        for (JsonNode attr : attrsNode) {
            String key = attr.path("key").asText("");
            if (key.isBlank()) continue;
            JsonNode val = attr.path("value");
            if (val.has("stringValue")) map.put(key, val.path("stringValue").asText());
            else if (val.has("intValue")) map.put(key, val.path("intValue").asText());
            else if (val.has("boolValue")) map.put(key, String.valueOf(val.path("boolValue").asBoolean()));
            else if (val.has("doubleValue")) map.put(key, String.valueOf(val.path("doubleValue").asDouble()));
        }
        return map;
    }

    private String mapOtlpKind(JsonNode kindNode) {
        if (kindNode.isTextual()) return kindNode.asText().replace("SPAN_KIND_", "");
        return switch (kindNode.asInt(1)) {
            case 2 -> "SERVER";
            case 3 -> "CLIENT";
            case 4 -> "PRODUCER";
            case 5 -> "CONSUMER";
            default -> "INTERNAL";
        };
    }

    private String mapOtlpStatusCode(JsonNode codeNode) {
        if (codeNode.isTextual()) return codeNode.asText().replace("STATUS_CODE_", "");
        return switch (codeNode.asInt(0)) {
            case 1 -> "OK";
            case 2 -> "ERROR";
            default -> "UNSET";
        };
    }
}
