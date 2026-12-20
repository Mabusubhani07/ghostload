package io.ghostload.contracts.v1;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Versioned v1 semantic lifecycle event emitted by GHOSTLOAD SDKs.
 * Phase 3 additive fields remain nullable for full backward compatibility with v1.0 producers.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LifecycleEventV1(
        String schemaVersion,
        String eventId,
        LifecycleEventType eventType,
        Instant eventTimestamp,
        String serviceName,
        String operationId,
        String operationName,
        String traceId,
        String spanId,
        String parentSpanId,
        String resultId,
        String consumerId,
        String jobId,
        String messageId,
        String idempotencyKey,
        String resourceId,
        String cancellationReason,
        Boolean mandatorySideEffect,
        Long durationMs,
        Long cpuTimeMs,
        Long allocatedBytes,
        Map<String, String> attributes,
        // Phase 3 additive semantic fields (nullable, backward compatible)
        String equivalenceKey,
        String dataVersion,
        Integer retryAttempt,
        Long cacheTtlMs,
        Long cacheSizeBytes,
        String queryFingerprint,
        Integer rowsReturned,
        Integer rowsUsed,
        Boolean writeOperation,
        Boolean compensationJob,
        Integer expectedConsumers,
        Boolean discardedResult
) {
    public static final String SCHEMA_VERSION_V1 = "1.0";

    /**
     * Backward-compatible 22-arg constructor matching Phase 1/2 callers.
     */
    public LifecycleEventV1(
            String schemaVersion, String eventId, LifecycleEventType eventType, Instant eventTimestamp,
            String serviceName, String operationId, String operationName, String traceId, String spanId,
            String parentSpanId, String resultId, String consumerId, String jobId, String messageId,
            String idempotencyKey, String resourceId, String cancellationReason, Boolean mandatorySideEffect,
            Long durationMs, Long cpuTimeMs, Long allocatedBytes, Map<String, String> attributes) {
        this(schemaVersion, eventId, eventType, eventTimestamp, serviceName, operationId, operationName,
                traceId, spanId, parentSpanId, resultId, consumerId, jobId, messageId, idempotencyKey,
                resourceId, cancellationReason, mandatorySideEffect, durationMs, cpuTimeMs, allocatedBytes,
                attributes, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
