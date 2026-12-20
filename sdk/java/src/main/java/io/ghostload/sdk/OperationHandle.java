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
 * Measures actual JVM thread CPU time independently from wall-clock duration and
 * emits explicit semantic signals for lineage, consumption, jobs, cache, queries, and retries.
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
    private String equivalenceKey;
    private String dataVersion;
    private String idempotencyKey;
    private Integer retryAttempt;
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

    public OperationHandle withEquivalence(String equivalenceKey, String dataVersion) {
        this.equivalenceKey = equivalenceKey;
        this.dataVersion = dataVersion;
        return this;
    }

    public OperationHandle withIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
        return this;
    }

    void emitStarted() {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.OPERATION_STARTED, startedAt, serviceName, operationId, operationName,
                traceId, spanId, null, null, null, null, null, idempotencyKey, null, null,
                mandatorySideEffect, null, 0L, null, baseAttributes,
                equivalenceKey, dataVersion, retryAttempt, null, null, null, null, null, null, null, null, null
        ));
    }

    public void markOperationCancelled(String reason) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.OPERATION_CANCELLED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, null, null, null, null, idempotencyKey, null,
                reason != null ? reason : "CLIENT_DISCONNECTED", mandatorySideEffect,
                elapsedWallMs(), elapsedCpuMs(), null, baseAttributes,
                equivalenceKey, dataVersion, retryAttempt, null, null, null, null, null, null, null, null, null
        ));
    }

    public void recordRetryAttempt(int attemptNumber, String retryIdempotencyKey, String reason) {
        this.retryAttempt = attemptNumber;
        if (retryIdempotencyKey != null) this.idempotencyKey = retryIdempotencyKey;
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.OPERATION_RETRIED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, null, null, null, null, this.idempotencyKey, null, reason,
                mandatorySideEffect, elapsedWallMs(), elapsedCpuMs(), null, baseAttributes,
                equivalenceKey, dataVersion, attemptNumber, null, null, null, null, null, null, null, null, null
        ));
    }

    public void registerResult(String resultId) {
        registerResult(resultId, 1);
    }

    public void registerResult(String resultId, int expectedConsumers) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.RESULT_REGISTERED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, resultId, null, null, null, idempotencyKey, null, null,
                mandatorySideEffect, null, null, null, baseAttributes,
                equivalenceKey, dataVersion, null, null, null, null, null, null, null, null, expectedConsumers, null
        ));
    }

    public void markResultConsumed(String resultId, String consumerId) {
        emitSimple(LifecycleEventType.RESULT_CONSUMED, resultId, consumerId, null, null, null, null);
    }

    public void markResultDiscarded(String resultId, String reason) {
        emitSimple(LifecycleEventType.RESULT_DISCARDED, resultId, null, null, null, null, reason);
    }

    public void registerDependency(String resourceId) {
        emitSimple(LifecycleEventType.DEPENDENCY_REGISTERED, null, null, null, null, resourceId, null);
    }

    public void markOutcomeAchieved(String outcomeId) {
        emitSimple(LifecycleEventType.OUTCOME_ACHIEVED, outcomeId, null, null, null, null, null);
    }

    public void registerBackgroundJob(String jobId) {
        registerBackgroundJob(jobId, false);
    }

    public void registerBackgroundJob(String jobId, boolean compensationOrAudit) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.BACKGROUND_JOB_REGISTERED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, null, null, jobId, null, idempotencyKey, null, null,
                mandatorySideEffect, null, null, null, baseAttributes,
                null, null, null, null, null, null, null, null, null, compensationOrAudit, null, null
        ));
    }

    public void startBackgroundJob(String jobId, String jobName, boolean compensationOrAudit) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.BACKGROUND_JOB_STARTED, Instant.now(), serviceName, operationId,
                jobName != null ? jobName : operationName, traceId, spanId, null,
                null, null, jobId, null, idempotencyKey, null, null,
                mandatorySideEffect, null, 0L, null, baseAttributes,
                null, null, null, null, null, null, null, null, null, compensationOrAudit, null, null
        ));
    }

    public void completeBackgroundJob(String jobId, long jobDurationMs, Long jobCpuMs, boolean compensationOrAudit) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.BACKGROUND_JOB_COMPLETED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, null, null, jobId, null, idempotencyKey, null, null,
                mandatorySideEffect, jobDurationMs, jobCpuMs, null, baseAttributes,
                null, null, null, null, null, null, null, null, null, compensationOrAudit, null, null
        ));
    }

    public void invalidateJob(String jobId, String reason) {
        emitSimple(LifecycleEventType.BACKGROUND_JOB_INVALIDATED, null, null, jobId, null, null, reason);
    }

    public void publishMessage(String messageId, String topic) {
        emitSimple(LifecycleEventType.MESSAGE_PUBLISHED, null, null, null, messageId, topic, null);
    }

    public void consumeMessage(String messageId, String topic) {
        emitSimple(LifecycleEventType.MESSAGE_CONSUMED, null, null, null, messageId, topic, null);
    }

    public void registerCacheInsert(String cacheKey, long sizeBytes, long ttlMs, long fillCostMs) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.CACHE_INSERTED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, null, null, null, null, null, cacheKey, null,
                mandatorySideEffect, fillCostMs, null, sizeBytes, baseAttributes,
                null, null, null, ttlMs, sizeBytes, null, null, null, null, null, null, null
        ));
    }

    public void registerCacheAccess(String cacheKey, boolean hit) {
        Map<String, String> attrs = new LinkedHashMap<>(baseAttributes);
        attrs.put("cache.hit", String.valueOf(hit));
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.CACHE_ACCESSED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, null, null, null, null, null, cacheKey, null,
                mandatorySideEffect, null, null, null, attrs
        ));
    }

    public void registerCacheExpired(String cacheKey, String reason) {
        emitSimple(LifecycleEventType.CACHE_EXPIRED, null, null, null, null, cacheKey, reason);
    }

    public void recordDatabaseQuery(String normalizedFingerprint, long executionMs, int rowsReturned,
                                    int rowsUsed, boolean writeOperation, boolean resultDiscarded) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.QUERY_EXECUTED, Instant.now(), serviceName, operationId, operationName,
                traceId, spanId, null, null, null, null, null, null, null, null,
                mandatorySideEffect, executionMs, null, null, baseAttributes,
                null, null, null, null, null, normalizedFingerprint, rowsReturned, rowsUsed,
                writeOperation, null, null, resultDiscarded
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
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                LifecycleEventType.OPERATION_COMPLETED, end, serviceName, operationId, operationName,
                traceId, spanId, null, null, null, null, null, idempotencyKey, null, null,
                mandatorySideEffect, wallMs, cpuMs, null, baseAttributes,
                equivalenceKey, dataVersion, retryAttempt, null, null, null, null, null, null, null, null, null
        ));
    }

    @Override
    public void close() {
        complete(1);
    }

    private void emitSimple(LifecycleEventType type, String resultId, String consumerId,
                            String jobId, String messageId, String resourceId, String reason) {
        client.enqueueLifecycleEvent(new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1, UUID.randomUUID().toString(),
                type, Instant.now(), serviceName, operationId, operationName, traceId, spanId, null,
                resultId, consumerId, jobId, messageId, idempotencyKey, resourceId, reason,
                mandatorySideEffect, null, null, null, baseAttributes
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
