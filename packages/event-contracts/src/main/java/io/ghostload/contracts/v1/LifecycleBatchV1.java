package io.ghostload.contracts.v1;

import java.util.List;

/**
 * Batch envelope for GHOSTLOAD semantic lifecycle telemetry ingestion.
 */
public record LifecycleBatchV1(
        String schemaVersion,
        String sdkName,
        String sdkVersion,
        long droppedEventsSinceLastBatch,
        List<LifecycleEventV1> events
) {
}
