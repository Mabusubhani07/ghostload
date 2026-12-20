package io.ghostload.contracts.v1;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Versioned v1 semantic lifecycle event emitted by GHOSTLOAD SDKs.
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
        Map<String, String> attributes
) {
    public static final String SCHEMA_VERSION_V1 = "1.0";
}
