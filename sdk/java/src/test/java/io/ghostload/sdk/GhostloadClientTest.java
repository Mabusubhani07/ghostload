package io.ghostload.sdk;

import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.contracts.v1.LifecycleEventV1;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GhostloadClientTest {

    @Test
    void shedsLoadWithoutBlockingWhenQueueIsFull() {
        GhostloadConfig cfg = new GhostloadConfig(
                "http://127.0.0.1:19999", "", "test-service", 16, 8, Duration.ofSeconds(60), Duration.ofMillis(200));
        try (GhostloadClient client = new GhostloadClient(cfg)) {
            for (int i = 0; i < 30; i++) {
                client.enqueueLifecycleEvent(new LifecycleEventV1(
                        LifecycleEventV1.SCHEMA_VERSION_V1, "evt-" + i, LifecycleEventType.OPERATION_STARTED,
                        Instant.now(), "test-service", "op-" + i, "GET /test",
                        null, null, null, null, null, null, null, null, null, null,
                        false, null, null, null, Map.of()
                ));
            }
            assertEquals(16, client.getPendingLifecycleCount());
            assertEquals(14, client.getDroppedEventsCount());
        }
    }

    @Test
    void operationHandleEmitsLifecycleSequence() {
        GhostloadConfig cfg = new GhostloadConfig(
                "http://127.0.0.1:19999", "", "test-service", 64, 32, Duration.ofSeconds(60), Duration.ofMillis(200));
        try (GhostloadClient client = new GhostloadClient(cfg)) {
            OperationHandle handle = client.startOperation("GET /api/reports/expensive");
            handle.markOperationCancelled("CLIENT_DISCONNECTED");
            handle.registerResult("res-1");
            handle.markResultDiscarded("res-1", "CLIENT_GONE");
            handle.complete(1);
            assertTrue(client.getPendingLifecycleCount() >= 5);
        }
    }
}
