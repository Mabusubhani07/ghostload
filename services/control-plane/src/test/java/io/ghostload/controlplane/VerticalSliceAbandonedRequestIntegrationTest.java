package io.ghostload.controlplane;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.ghostload.contracts.v1.LifecycleBatchV1;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.contracts.v1.LifecycleEventV1;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VerticalSliceAbandonedRequestIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullVerticalSliceDetectsAbandonedRequestAndGuardsFalsePositives() throws Exception {
        // 1. Register user + organization
        String email = "sre-" + UUID.randomUUID().toString().substring(0, 6) + "@ghostload.local";
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "fullName", "Principal SRE",
                                "password", "StrongPass!123",
                                "organizationName", "Acme Core Infra"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode regJson = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String jwt = regJson.get("accessToken").asText();
        String orgId = regJson.get("defaultOrganizationId").asText();

        // 2. Create project & workload-lab environment
        MvcResult projRes = mockMvc.perform(post("/api/v1/organizations/" + orgId + "/projects")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Catalog Platform", "description", "Core search & reports"))))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult envRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/environments")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "lab-local", "envType", "LAB", "workloadLab", true))))
                .andExpect(status().isCreated())
                .andReturn();
        String envId = objectMapper.readTree(envRes.getResponse().getContentAsString()).get("id").asText();

        // Verify genuine empty state before any telemetry
        MvcResult emptyOverview = mockMvc.perform(get("/api/v1/overview?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        assertFalse(objectMapper.readTree(emptyOverview.getResponse().getContentAsString()).get("connected").asBoolean());

        // 3. Create scoped ingestion credential
        MvcResult credRes = mockMvc.perform(post("/api/v1/environments/" + envId + "/credentials")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "catalog-java-sdk"))))
                .andExpect(status().isCreated())
                .andReturn();
        String apiKey = objectMapper.readTree(credRes.getResponse().getContentAsString()).get("apiKey").asText();
        assertTrue(apiKey.startsWith("gl_live_"));

        // 4. Ping connectivity check (valid key -> 200, invalid -> 401)
        mockMvc.perform(post("/api/v1/telemetry/ping").header("X-Ghostload-Key", apiKey))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/telemetry/ping").header("X-Ghostload-Key", "gl_live_invalid"))
                .andExpect(status().isUnauthorized());

        // 5. Scenario A: Inefficient abandoned request (disconnects at +150ms, runs +800ms more, discards result)
        // Also test out-of-order arrival (COMPLETED sent before CANCELLED) and sensitive attribute redaction
        Instant t0 = Instant.parse("2026-12-20T10:00:00Z");
        String opAbandoned = "op-abandoned-" + UUID.randomUUID();
        String traceAbandoned = "4bf92f3577b34da6a3ce929d0e0e4701";
        String rootSpanId = "00f067aa0ba90201";
        String dbSpanId = "00f067aa0ba90202";

        LifecycleEventV1 started = new LifecycleEventV1("1.0", "evt-a1", LifecycleEventType.OPERATION_STARTED,
                t0, "catalog-query-service", opAbandoned, "GET /api/reports/expensive", traceAbandoned, rootSpanId, null,
                null, null, null, null, null, null, null, false, null, 0L, null,
                Map.of("http.route", "/api/reports/expensive", "authorization", "Bearer secret-should-redact"));
        LifecycleEventV1 completed = new LifecycleEventV1("1.0", "evt-a4", LifecycleEventType.OPERATION_COMPLETED,
                t0.plusMillis(950), "catalog-query-service", opAbandoned, "GET /api/reports/expensive", traceAbandoned, rootSpanId, null,
                null, null, null, null, null, null, null, false, 950L, 410L, null, Map.of());
        LifecycleEventV1 cancelled = new LifecycleEventV1("1.0", "evt-a2", LifecycleEventType.OPERATION_CANCELLED,
                t0.plusMillis(150), "catalog-query-service", opAbandoned, "GET /api/reports/expensive", traceAbandoned, rootSpanId, null,
                null, null, null, null, null, null, "CLIENT_DISCONNECTED", false, 150L, 50L, null, Map.of());
        LifecycleEventV1 discarded = new LifecycleEventV1("1.0", "evt-a3", LifecycleEventType.RESULT_DISCARDED,
                t0.plusMillis(945), "catalog-query-service", opAbandoned, "GET /api/reports/expensive", traceAbandoned, rootSpanId, null,
                "res-a1", null, null, null, null, null, "CLIENT_GONE", false, null, null, null, Map.of());

        LifecycleBatchV1 batch = new LifecycleBatchV1("1.0", "ghostload-sdk-java", "0.2.0", 0L,
                List.of(started, completed, cancelled, discarded, cancelled)); // includes duplicate 'cancelled'

        MvcResult ingestRes = mockMvc.perform(post("/api/v1/telemetry/lifecycle")
                        .header("X-Ghostload-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode ack = objectMapper.readTree(ingestRes.getResponse().getContentAsString());
        assertEquals(4, ack.get("accepted").asInt());
        assertEquals(1, ack.get("deduplicated").asInt());

        // Ingest correlated OTLP trace span (DB query continuing after cancel)
        Map<String, Object> otlpPayload = Map.of("resourceSpans", List.of(Map.of(
                "resource", Map.of("attributes", List.of(
                        Map.of("key", "service.name", "value", Map.of("stringValue", "catalog-query-service"))
                )),
                "scopeSpans", List.of(Map.of(
                        "spans", List.of(Map.of(
                                "traceId", traceAbandoned,
                                "spanId", dbSpanId,
                                "parentSpanId", rootSpanId,
                                "name", "SELECT heavy_report_aggregation",
                                "kind", 3,
                                "startTimeUnixNano", t0.plusMillis(200).getEpochSecond() * 1_000_000_000L + t0.plusMillis(200).getNano(),
                                "endTimeUnixNano", t0.plusMillis(920).getEpochSecond() * 1_000_000_000L + t0.plusMillis(920).getNano(),
                                "attributes", List.of(
                                        Map.of("key", "ghostload.operation_id", "value", Map.of("stringValue", opAbandoned)),
                                        Map.of("key", "db.system", "value", Map.of("stringValue", "postgresql"))
                                ),
                                "status", Map.of("code", 1)
                        ))
                ))
        )));
        mockMvc.perform(post("/api/v1/telemetry/otlp/v1/traces")
                        .header("X-Ghostload-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(otlpPayload)))
                .andExpect(status().isOk());

        // 6. Scenario B (False-Positive Control): Mandatory side-effect critical checkout disconnects early
        String opCritical = "op-critical-" + UUID.randomUUID();
        LifecycleBatchV1 criticalBatch = new LifecycleBatchV1("1.0", "ghostload-sdk-java", "0.2.0", 0L, List.of(
                new LifecycleEventV1("1.0", "evt-c1", LifecycleEventType.OPERATION_STARTED,
                        t0, "catalog-query-service", opCritical, "POST /api/orders/critical-checkout", null, null, null,
                        null, null, null, null, null, null, null, true, null, 0L, null, Map.of()),
                new LifecycleEventV1("1.0", "evt-c2", LifecycleEventType.OPERATION_CANCELLED,
                        t0.plusMillis(100), "catalog-query-service", opCritical, "POST /api/orders/critical-checkout", null, null, null,
                        null, null, null, null, null, null, "CLIENT_DISCONNECTED", true, 100L, 20L, null, Map.of()),
                new LifecycleEventV1("1.0", "evt-c3", LifecycleEventType.OUTCOME_ACHIEVED,
                        t0.plusMillis(750), "catalog-query-service", opCritical, "POST /api/orders/critical-checkout", null, null, null,
                        "order-991", null, null, null, null, null, null, true, null, null, null, Map.of()),
                new LifecycleEventV1("1.0", "evt-c4", LifecycleEventType.OPERATION_COMPLETED,
                        t0.plusMillis(800), "catalog-query-service", opCritical, "POST /api/orders/critical-checkout", null, null, null,
                        null, null, null, null, null, null, null, true, 800L, 200L, null, Map.of())
        ));
        mockMvc.perform(post("/api/v1/telemetry/lifecycle")
                        .header("X-Ghostload-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(criticalBatch)))
                .andExpect(status().isOk());

        // 7. Scenario C (Optimized path): Cancels within 20ms (< 150ms threshold) -> must NOT fire finding
        String opOptimized = "op-optimized-" + UUID.randomUUID();
        LifecycleBatchV1 optimizedBatch = new LifecycleBatchV1("1.0", "ghostload-sdk-java", "0.2.0", 0L, List.of(
                new LifecycleEventV1("1.0", "evt-o1", LifecycleEventType.OPERATION_STARTED,
                        t0, "catalog-query-service", opOptimized, "GET /api/reports/expensive?optimized", null, null, null,
                        null, null, null, null, null, null, null, false, null, 0L, null, Map.of()),
                new LifecycleEventV1("1.0", "evt-o2", LifecycleEventType.OPERATION_CANCELLED,
                        t0.plusMillis(150), "catalog-query-service", opOptimized, "GET /api/reports/expensive?optimized", null, null, null,
                        null, null, null, null, null, null, "CLIENT_DISCONNECTED", false, 150L, 40L, null, Map.of()),
                new LifecycleEventV1("1.0", "evt-o3", LifecycleEventType.OPERATION_COMPLETED,
                        t0.plusMillis(170), "catalog-query-service", opOptimized, "GET /api/reports/expensive?optimized", null, null, null,
                        null, null, null, null, null, null, null, false, 170L, 45L, null, Map.of())
        ));
        mockMvc.perform(post("/api/v1/telemetry/lifecycle")
                        .header("X-Ghostload-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(optimizedBatch)))
                .andExpect(status().isOk());

        // 8. Verify ONLY Scenario A produced a finding, with CONFIRMED confidence & evidence
        MvcResult findingsRes = mockMvc.perform(get("/api/v1/findings?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode findings = objectMapper.readTree(findingsRes.getResponse().getContentAsString());
        assertEquals(1, findings.size(), "Only the inefficient abandoned request should be flagged.");
        JsonNode f = findings.get(0);
        assertEquals("GL-RULE-001", f.get("ruleId").asText());
        assertEquals("CONFIRMED", f.get("confidence").asText());
        assertEquals(800L, f.get("postCancelDurationMs").asLong());
        assertEquals(360L, f.get("avoidableCpuMs").asLong());
        String findingId = f.get("id").asText();
        String computationId = f.get("computationId").asText();

        // Inspect finding detail + clickable evidence
        MvcResult detailRes = mockMvc.perform(get("/api/v1/findings/" + findingId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode detail = objectMapper.readTree(detailRes.getResponse().getContentAsString());
        assertTrue(detail.get("evidence").size() >= 4);
        assertTrue(detailRes.getResponse().getContentAsString().contains("[REDACTED]"));
        assertFalse(detailRes.getResponse().getContentAsString().contains("secret-should-redact"));

        // Inspect lineage graph
        MvcResult lineageRes = mockMvc.perform(get("/api/v1/computations/" + computationId + "/lineage")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode lineage = objectMapper.readTree(lineageRes.getResponse().getContentAsString());
        assertTrue(lineage.get("nodes").size() >= 4);
        assertTrue(lineage.get("edges").size() >= 3);

        // Acknowledge finding and verify audit log
        mockMvc.perform(patch("/api/v1/findings/" + findingId + "/status")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "ACKNOWLEDGED", "note", "Triaged by SRE"))))
                .andExpect(status().isOk());

        MvcResult auditRes = mockMvc.perform(get("/api/v1/audit?organizationId=" + orgId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(auditRes.getResponse().getContentAsString().contains("FINDING_STATUS_UPDATED"));
    }
}
