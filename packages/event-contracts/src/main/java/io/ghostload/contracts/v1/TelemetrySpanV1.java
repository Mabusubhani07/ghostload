package io.ghostload.contracts.v1;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Normalized internal representation of an ingested OpenTelemetry span.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TelemetrySpanV1(
        String spanId,
        String parentSpanId,
        String traceId,
        String operationId,
        String serviceName,
        String spanName,
        String spanKind,
        String statusCode,
        String statusMessage,
        Instant startTime,
        Instant endTime,
        long durationMs,
        Map<String, String> attributes
) {
}
