package io.ghostload.sdk;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.ghostload.contracts.v1.LifecycleBatchV1;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.contracts.v1.LifecycleEventV1;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Production-grade non-blocking GHOSTLOAD Java SDK.
 * Uses a bounded queue to guarantee monitored application threads are never blocked or failed
 * when GHOSTLOAD telemetry ingestion is slow or unreachable.
 */
public class GhostloadClient implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(GhostloadClient.class);
    public static final String SDK_NAME = "ghostload-sdk-java";
    public static final String SDK_VERSION = "0.2.0";

    private final GhostloadConfig config;
    private final AtomicReference<String> dynamicApiKey;
    private final ArrayBlockingQueue<LifecycleEventV1> lifecycleQueue;
    private final ArrayBlockingQueue<Map<String, Object>> otlpSpanQueue;
    private final AtomicLong droppedEvents = new AtomicLong(0);
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService scheduler;
    private final SecureRandom random = new SecureRandom();
    private final Object flushLock = new Object();

    public GhostloadClient(GhostloadConfig config) {
        this.config = config;
        this.dynamicApiKey = new AtomicReference<>(config.apiKey());
        this.lifecycleQueue = new ArrayBlockingQueue<>(Math.max(16, config.maxQueueSize()));
        this.otlpSpanQueue = new ArrayBlockingQueue<>(Math.max(16, config.maxQueueSize()));
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(config.httpTimeout())
                .build();
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ghostload-sdk-flusher");
            t.setDaemon(true);
            return t;
        });
        long intervalMs = Math.max(100L, config.flushInterval().toMillis());
        this.scheduler.scheduleAtFixedRate(this::flushQuietly, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
    }

    public void updateApiKey(String newApiKey) {
        this.dynamicApiKey.set(newApiKey);
    }

    public String getActiveApiKeyPrefix() {
        String key = dynamicApiKey.get();
        if (key == null || key.length() < 16) return "unconfigured";
        return key.substring(0, 16) + "...";
    }

    public OperationHandle startOperation(String operationName, boolean mandatorySideEffect, Map<String, String> attributes) {
        return startOperation(operationName, mandatorySideEffect, null, null, null, attributes);
    }

    public OperationHandle startOperation(String operationName, boolean mandatorySideEffect,
                                          String equivalenceKey, String dataVersion, String idempotencyKey,
                                          Map<String, String> attributes) {
        String operationId = "op-" + UUID.randomUUID();
        String traceId = randomHex(16);
        String spanId = randomHex(8);
        OperationHandle handle = new OperationHandle(
                this, config.serviceName(), operationId, operationName, traceId, spanId, mandatorySideEffect, attributes
        );
        if (equivalenceKey != null || dataVersion != null) {
            handle.withEquivalence(equivalenceKey, dataVersion);
        }
        if (idempotencyKey != null) {
            handle.withIdempotencyKey(idempotencyKey);
        }
        handle.emitStarted();
        return handle;
    }

    public OperationHandle startOperation(String operationName) {
        return startOperation(operationName, false, Map.of());
    }

    public boolean enqueueLifecycleEvent(LifecycleEventV1 event) {
        boolean offered = lifecycleQueue.offer(event);
        if (!offered) {
            droppedEvents.incrementAndGet();
        }
        return offered;
    }

    public boolean enqueueOtlpSpan(String traceId, String spanId, String parentSpanId,
                                   String operationId, String spanName, int spanKind,
                                   Instant startTime, Instant endTime, int statusCode,
                                   Map<String, String> attributes) {
        Map<String, Object> span = new LinkedHashMap<>();
        span.put("traceId", traceId);
        span.put("spanId", spanId);
        if (parentSpanId != null && !parentSpanId.isBlank()) {
            span.put("parentSpanId", parentSpanId);
        }
        span.put("name", spanName);
        span.put("kind", spanKind);
        span.put("startTimeUnixNano", toUnixNanos(startTime));
        span.put("endTimeUnixNano", toUnixNanos(endTime));

        List<Map<String, Object>> attrList = new ArrayList<>();
        attrList.add(otlpStringAttr("ghostload.operation_id", operationId));
        if (attributes != null) {
            for (Map.Entry<String, String> e : attributes.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    attrList.add(otlpStringAttr(e.getKey(), e.getValue()));
                }
            }
        }
        span.put("attributes", attrList);
        span.put("status", Map.of("code", statusCode));

        boolean offered = otlpSpanQueue.offer(span);
        if (!offered) {
            droppedEvents.incrementAndGet();
        }
        return offered;
    }

    public void flush() {
        String key = dynamicApiKey.get();
        if (key == null || key.isBlank()) {
            return;
        }
        synchronized (flushLock) {
            flushLifecycle(key);
            flushOtlpSpans(key);
        }
    }

    public long getDroppedEventsCount() {
        return droppedEvents.get();
    }

    public int getPendingLifecycleCount() {
        return lifecycleQueue.size();
    }

    private void flushQuietly() {
        try {
            flush();
        } catch (Exception ex) {
            log.debug("GHOSTLOAD SDK background flush failed: {}", ex.getMessage());
        }
    }

    private void flushLifecycle(String apiKey) {
        List<LifecycleEventV1> batch = new ArrayList<>(config.maxBatchSize());
        lifecycleQueue.drainTo(batch, config.maxBatchSize());
        if (batch.isEmpty()) return;

        long dropped = droppedEvents.getAndSet(0);
        LifecycleBatchV1 payload = new LifecycleBatchV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, SDK_NAME, SDK_VERSION, dropped, batch
        );
        postJson(config.endpointBaseUrl() + "/api/v1/telemetry/lifecycle", apiKey, payload);
    }

    private void flushOtlpSpans(String apiKey) {
        List<Map<String, Object>> spans = new ArrayList<>(config.maxBatchSize());
        otlpSpanQueue.drainTo(spans, config.maxBatchSize());
        if (spans.isEmpty()) return;

        Map<String, Object> resource = Map.of("attributes", List.of(
                otlpStringAttr("service.name", config.serviceName()),
                otlpStringAttr("telemetry.sdk.name", SDK_NAME),
                otlpStringAttr("telemetry.sdk.version", SDK_VERSION)
        ));
        Map<String, Object> scopeSpan = Map.of(
                "scope", Map.of("name", SDK_NAME, "version", SDK_VERSION),
                "spans", spans
        );
        Map<String, Object> otlpPayload = Map.of(
                "resourceSpans", List.of(Map.of(
                        "resource", resource,
                        "scopeSpans", List.of(scopeSpan)
                ))
        );
        postJson(config.endpointBaseUrl() + "/api/v1/telemetry/otlp/v1/traces", apiKey, otlpPayload);
    }

    private void postJson(String url, String apiKey, Object body) {
        try {
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(config.httpTimeout())
                    .header("Content-Type", "application/json")
                    .header("X-Ghostload-Key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                log.warn("GHOSTLOAD ingestion returned HTTP {} for {}", response.statusCode(), url);
            }
        } catch (Exception ex) {
            log.debug("GHOSTLOAD telemetry delivery failed ({}): {}", url, ex.getMessage());
        }
    }

    private static Map<String, Object> otlpStringAttr(String key, String value) {
        return Map.of("key", key, "value", Map.of("stringValue", value));
    }

    private static long toUnixNanos(Instant instant) {
        return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
    }

    public String randomHex(int byteLen) {
        byte[] bytes = new byte[byteLen];
        random.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    @Override
    public void close() {
        flushQuietly();
        scheduler.shutdownNow();
    }
}
