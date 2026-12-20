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

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AllTwelveRulesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void verifiesRules007Through012AndAsyncIngestionPipeline() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        JsonNode reg = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "r12-" + suffix + "@ghostload.local",
                                "fullName", "Detection Architect",
                                "password", "StrongPass!123",
                                "organizationName", "All Twelve Rules Org"
                        ))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String jwt = reg.get("accessToken").asText();
        String orgId = reg.get("defaultOrganizationId").asText();

        String projId = objectMapper.readTree(mockMvc.perform(post("/api/v1/organizations/" + orgId + "/projects")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Full Rules", "description", "12 rules"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String envId = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projId + "/environments")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "rules-lab", "envType", "LAB", "workloadLab", true))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String apiKey = objectMapper.readTree(mockMvc.perform(post("/api/v1/environments/" + envId + "/credentials")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "r12-key"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("apiKey").asText();

        // Confirm all 12 built-in rules are seeded in DB
        JsonNode allRules = objectMapper.readTree(mockMvc.perform(get("/api/v1/rules")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(12, allRules.size());

        Instant t0 = Instant.now();

        // GL-RULE-007: Duplicate message consumption on same messageId
        ingest(apiKey, List.of(
                new LifecycleEventV1("1.0", "r7-1", LifecycleEventType.MESSAGE_CONSUMED, t0, "msg-worker", "op-m1", "CONSUME order.events",
                        null, null, null, null, null, null, "msg-dup-1", null, "order.events", null, false, 40L, 20L, null, Map.of()),
                new LifecycleEventV1("1.0", "r7-2", LifecycleEventType.MESSAGE_CONSUMED, t0.plusMillis(20), "msg-worker", "op-m2", "CONSUME order.events",
                        null, null, null, null, null, null, "msg-dup-1", null, "order.events", null, false, 40L, 20L, null, Map.of())
        ));

        // GL-RULE-008: Downstream service call whose parent result is discarded
        ingest(apiKey, List.of(
                new LifecycleEventV1("1.0", "r8-1", LifecycleEventType.OPERATION_STARTED, t0, "enrich-svc", "op-e1", "GET /enrich",
                        null, null, null, null, null, null, null, null, null, null, false, null, 0L, null, Map.of()),
                new LifecycleEventV1("1.0", "r8-2", LifecycleEventType.DEPENDENCY_REGISTERED, t0.plusMillis(10), "enrich-svc", "op-e1", "GET /enrich",
                        null, null, null, null, null, null, null, null, "external-pricing-api", null, false, null, null, null, Map.of()),
                new LifecycleEventV1("1.0", "r8-3", LifecycleEventType.RESULT_DISCARDED, t0.plusMillis(80), "enrich-svc", "op-e1", "GET /enrich",
                        null, null, null, "res-e1", null, null, null, null, null, "SUPERSEDED", false, null, null, null, Map.of())
        ));

        // GL-RULE-009: Overprovisioned agent (8 cores, 6% CPU utilization)
        mockMvc.perform(post("/api/v1/telemetry/agents/heartbeat")
                        .header("X-Ghostload-Key", apiKey).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("agentId", "agent-overprov-1"),
                                Map.entry("hostname", "big-node-01"),
                                Map.entry("serviceName", "overprov-svc"),
                                Map.entry("agentVersion", "0.8.0"),
                                Map.entry("osName", "linux"),
                                Map.entry("arch", "amd64"),
                                Map.entry("cpuCores", 8),
                                Map.entry("memoryLimitBytes", 16_000_000_000L),
                                Map.entry("cpuUtilization", 0.06),
                                Map.entry("memoryUsedBytes", 1_200_000_000L),
                                Map.entry("droppedTelemetryCount", 0L)
                        ))))
                .andExpect(status().isOk());
        ingest(apiKey, List.of(
                new LifecycleEventV1("1.0", "r9-1", LifecycleEventType.OPERATION_COMPLETED, t0, "overprov-svc", "op-ov1", "GET /ping",
                        null, null, null, null, null, null, null, null, null, null, false, 15L, 5L, null, Map.of())
        ));

        // GL-RULE-010: Stale scheduled task executing 3x with zero consumption
        for (int i = 0; i < 3; i++) {
            ingest(apiKey, List.of(
                    new LifecycleEventV1("1.0", "r10-" + i, LifecycleEventType.OPERATION_COMPLETED, t0.plusSeconds(i),
                            "cron-svc", "op-cron-" + i, "CRON export-legacy-csv", null, null, null,
                            null, null, null, null, null, null, null, false, 120L, 60L, null,
                            Map.of("scheduled.task", "true"))
            ));
        }

        // GL-RULE-011: Computation continuing 350ms after INPUT_INVALIDATED
        ingest(apiKey, List.of(
                new LifecycleEventV1("1.0", "r11-1", LifecycleEventType.OPERATION_STARTED, t0, "calc-svc", "op-inv1", "POST /reprice",
                        null, null, null, null, null, null, null, null, null, null, false, null, 0L, null, Map.of()),
                new LifecycleEventV1("1.0", "r11-2", LifecycleEventType.INPUT_INVALIDATED, t0.plusMillis(50), "calc-svc", "op-inv1", "POST /reprice",
                        null, null, null, null, null, null, null, null, null, "CATALOG_VERSION_SUPERSEDED", false, null, null, null, Map.of()),
                new LifecycleEventV1("1.0", "r11-3", LifecycleEventType.OPERATION_COMPLETED, t0.plusMillis(400), "calc-svc", "op-inv1", "POST /reprice",
                        null, null, null, null, null, null, null, null, null, null, false, 400L, 280L, null, Map.of())
        ));

        // GL-RULE-012: Redundant 3 MiB payload transfer with <10% field utilization
        ingest(apiKey, List.of(
                new LifecycleEventV1("1.0", "r12-1", LifecycleEventType.OPERATION_COMPLETED, t0, "export-svc", "op-xfer1", "GET /api/full-dump",
                        null, null, null, null, null, null, null, null, null, null, false, 180L, 90L, 3_145_728L,
                        Map.of("payload.utilization", "0.04"))
        ));

        // Verify async ingestion endpoint returns 202 Accepted and exposes stats
        LifecycleBatchV1 asyncBatch = new LifecycleBatchV1("1.0", "async-test", "0.8.0", 0L, List.of(
                new LifecycleEventV1("1.0", "async-ev-1", LifecycleEventType.OPERATION_COMPLETED, t0, "async-svc", "op-async-1", "GET /fast",
                        null, null, null, null, null, null, null, null, null, null, false, 5L, 2L, null, Map.of())
        ));
        mockMvc.perform(post("/api/v1/telemetry/lifecycle/async")
                        .header("X-Ghostload-Key", apiKey).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(asyncBatch)))
                .andExpect(status().isAccepted());

        mockMvc.perform(get("/api/v1/telemetry/stats").header("X-Ghostload-Key", apiKey))
                .andExpect(status().isOk());

        // Assert all 6 new rules GL-RULE-007 through GL-RULE-012 triggered cleanly
        JsonNode findings = objectMapper.readTree(mockMvc.perform(get("/api/v1/findings?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        Set<String> fired = new HashSet<>();
        for (JsonNode f : findings) fired.add(f.get("ruleId").asText());

        assertTrue(fired.containsAll(Set.of(
                "GL-RULE-007", "GL-RULE-008", "GL-RULE-009", "GL-RULE-010", "GL-RULE-011", "GL-RULE-012")),
                "Expected GL-RULE-007..012 to fire, got: " + fired);
    }

    private void ingest(String apiKey, List<LifecycleEventV1> events) throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/lifecycle")
                        .header("X-Ghostload-Key", apiKey).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LifecycleBatchV1("1.0", "test", "0.8.0", 0L, events))))
                .andExpect(status().isOk());
    }
}
