package io.ghostload.sdk;

import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.contracts.v1.LifecycleEventV1;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Semantic lifecycle handle for a single traced operation.
 * Measures actual JVM thread CPU time independently from wall-clock duration.
 */
public class OperationHandle implements AutoCloseable {

    private static final ThreadMXBean THREAD_MX_BEAN = ManagementFactory.getThreadMXBean();

    private final GhostloadClient client;
    private final String serviceName;
    private final String operationId;
    private final String operationName;
    private final String traceId;
    private final String spanId;
    private final boolean mandatorySideEffect;
    private final Map<String, String> baseAttributes;
    private final Instant startedAt;
    private final long startCpuNanos;
    private boolean completed = false;

    OperationHandle(GhostloadClient client, String serviceName, String operationId, String operationName,
                    String traceId, String spanId, boolean mandatorySideEffect, Map<String, String> attributes) {
        this.client = client;
        this.serviceName = serviceName;
        this.operationId = operationId;
        this.operationName = operationName;
        this.traceId = traceId;
        this.spanId = spanId;
        this.mandatorySideEffect = mandatorySideEffect;
        this.baseAttributes = attributes != null ? new LinkedHashMap<>(attributes) : new LinkedHashMap<>();
        this.startedAt = Instant.now();
        this.startCpuNanos = currentThreadCpuNanos();
    }

    public String operationId() { return operationId; }
    public String traceId() { return traceId; }
    public String spanId() { return spanId; }

    void emitStarted() {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1,
                UUID.randomUUID().toString(),
                LifecycleEventType.OPERATION_STARTED,
                startedAt,
                serviceName,
                operationId,
                operationName,
                traceId,
                spanId,
                null,
                null, null, null, null, null, null, null,
                mandatorySideEffect,
                null, 0L, null,
                baseAttributes
        ));
    }

    public void markOperationCancelled(String reason) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1,
                UUID.randomUUID().toString(),
                LifecycleEventType.OPERATION_CANCELLED,
                Instant.now(),
                serviceName,
                operationId,
                operationName,
                traceId,
                spanId,
                null,
                null, null, null, null, null, null,
                reason != null ? reason : "CLIENT_DISCONNECTED",
                mandatorySideEffect,
                elapsedWallMs(),
                elapsedCpuMs(),
                null,
                baseAttributes
        ));
    }

    public void registerResult(String resultId) {
        emitSimple(LifecycleEventType.RESULT_REGISTERED, resultId, null, null, null, null);
    }

    public void markResultConsumed(String resultId, String consumerId) {
        emitSimple(LifecycleEventType.RESULT_CONSUMED, resultId, consumerId, null, null, null);
    }

    public void markResultDiscarded(String resultId, String reason) {
        emitSimple(LifecycleEventType.RESULT_DISCARDED, resultId, null, null, null, reason);
    }

    public void registerDependency(String resourceId) {
        emitSimple(LifecycleEventType.DEPENDENCY_REGISTERED, null, null, null, resourceId, null);
    }

    public void markOutcomeAchieved(String outcomeId) {
        emitSimple(LifecycleEventType.OUTCOME_ACHIEVED, outcomeId, null, null, null, null);
    }

    public void registerBackgroundJob(String jobId) {
        emitSimple(LifecycleEventType.BACKGROUND_JOB_REGISTERED, null, null, jobId, null, null);
    }

    public void invalidateJob(String jobId, String reason) {
        emitSimple(LifecycleEventType.BACKGROUND_JOB_INVALIDATED, null, null, jobId, null, reason);
    }

    public void registerCacheAccess(String cacheKey, boolean hit) {
        Map<String, String> attrs = new LinkedHashMap<>(baseAttributes);
        attrs.put("cache.hit", String.valueOf(hit));
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1,
                UUID.randomUUID().toString(),
                LifecycleEventType.CACHE_ACCESSED,
                Instant.now(),
                serviceName, operationId, operationName, traceId, spanId, null,
                null, null, null, null, null, cacheKey, null,
                mandatorySideEffect, null, null, null, attrs
        ));
    }

    public String recordChildSpan(String childSpanName, int otlpSpanKind, Instant start, Instant end,
                                  int otlpStatusCode, Map<String, String> attributes) {
        String childId = client.randomHex(8);
        client.enqueueOtlpSpan(traceId, childId, spanId, operationId, childSpanName, otlpSpanKind, start, end, otlpStatusCode, attributes);
        return childId;
    }

    public void complete(int otlpStatusCode) {
        if (completed) return;
        completed = true;
        Instant end = Instant.now();
        long wallMs = Math.max(0L, Duration.between(startedAt, end).toMillis());
        Long cpuMs = elapsedCpuMs();

        client.enqueueOtlpSpan(traceId, spanId, null, operationId, operationName, 2 /* SERVER */,
                startedAt, end, otlpStatusCode, baseAttributes);

        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1,
                UUID.randomUUID().toString(),
                LifecycleEventType.OPERATION_COMPLETED,
                end,
                serviceName,
                operationId,
                operationName,
                traceId,
                spanId,
                null,
                null, null, null, null, null, null, null,
                mandatorySideEffect,
                wallMs,
                cpuMs,
                null,
                baseAttributes
        ));
    }

    @Override
    public void close() {
        complete(1);
    }

    private void emitSimple(LifecycleEventType type, String resultId, String consumerId,
                            String jobId, String resourceId, String reason) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1,
                UUID.randomUUID().toString(),
                type,
                Instant.now(),
                serviceName,
                operationId,
                operationName,
                traceId,
                spanId,
                null,
                resultId, consumerId, jobId, null, null, resourceId, reason,
                mandatorySideEffect,
                null, null, null,
                baseAttributes
        ));
    }

    private long elapsedWallMs() {
        return Math.max(0L, Duration.between(startedAt, Instant.now()).toMillis());
    }

    private Long elapsedCpuMs() {
        if (startCpuNanos < 0) return null;
        long nowCpu = currentThreadCpuNanos();
        if (nowCpu < startCpuNanos) return null;
        return (nowCpu - startCpuNanos) / 1_000_000L;
    }

    private static long currentThreadCpuNanos() {
        try {
            if (THREAD_MX_BEAN.isCurrentThreadCpuTimeSupported()) {
                return THREAD_MX_BEAN.getCurrentThreadCpuTime();
            }
        } catch (Exception ignored) {
        }
        return -1L;
    }
}
