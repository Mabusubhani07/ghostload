package io.ghostload.contracts.v1;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LifecycleContractSerializationTest {

    @Test
    void roundTripsLifecycleBatchV1() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        Instant now = Instant.parse("2026-12-20T09:00:00Z");

        LifecycleEventV1 event = new LifecycleEventV1(
                LifecycleEventV1.SCHEMA_VERSION_V1,
                "evt-1",
                LifecycleEventType.OPERATION_CANCELLED,
                now,
                "catalog-query-service",
                "op-123",
                "GET /api/reports/expensive",
                "4bf92f3577b34da6a3ce929d0e0e4736",
                "00f067aa0ba902b7",
                null,
                "res-123",
                null,
                null,
                null,
                null,
                null,
                "CLIENT_DISCONNECTED",
                false,
                150L,
                42L,
                null,
                Map.of("http.route", "/api/reports/expensive")
        );

        LifecycleBatchV1 batch = new LifecycleBatchV1("1.0", "ghostload-sdk-java", "0.2.0", 0L, List.of(event));
        String json = mapper.writeValueAsString(batch);
        LifecycleBatchV1 restored = mapper.readValue(json, LifecycleBatchV1.class);

        assertEquals("1.0", restored.schemaVersion());
        assertEquals(1, restored.events().size());
        assertEquals(LifecycleEventType.OPERATION_CANCELLED, restored.events().get(0).eventType());
        assertEquals("CLIENT_DISCONNECTED", restored.events().get(0).cancellationReason());
        assertTrue(json.contains("catalog-query-service"));
    }
}
