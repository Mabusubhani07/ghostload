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
import java.util.ArrayList;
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
class Phase3ComputationIntelligenceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void detectsAllPhase3WasteRulesAndBlocksFalsePositives() throws Exception {
        // Setup isolated org, project, environment, and scoped ingestion key
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        JsonNode reg = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "p3-" + suffix + "@ghostload.local",
                                "fullName", "Phase3 Engineer",
                                "password", "StrongPass!123",
                                "organizationName", "Phase3 Intelligence Org"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String jwt = reg.get("accessToken").asText();
        String orgId = reg.get("defaultOrganizationId").asText();

        String projId = objectMapper.readTree(mockMvc.perform(post("/api/v1/organizations/" + orgId + "/projects")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "P3 Core", "description", "Intelligence"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        String envId = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projId + "/environments")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "p3-lab", "envType", "LAB", "workloadLab", true))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        String apiKey = objectMapper.readTree(mockMvc.perform(post("/api/v1/environments/" + envId + "/credentials")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "p3-sdk"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("apiKey").asText();

        Instant t0 = Instant.now();

        // 1. Multi-consumer tracking & Async message correlation
        String producerOp = "op-prod-" + suffix;
        String consumerOp = "op-cons-" + suffix;
        String msgId = "msg-async-" + suffix;
        ingest(apiKey, List.of(
                evt("e-mc-1", LifecycleEventType.OPERATION_STARTED, t0, "order-svc", producerOp, "POST /orders",
                        null, null, null, msgId, null, null, null, false, null, 0L, null, null, null, null, null, null, null, null, null, null, null, null),
                evt("e-mc-2", LifecycleEventType.RESULT_REGISTERED, t0.plusMillis(10), "order-svc", producerOp, "POST /orders",
                        "res-shared", null, null, null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, null, 2, null),
                evt("e-mc-3", LifecycleEventType.RESULT_CONSUMED, t0.plusMillis(20), "order-svc", producerOp, "POST /orders",
                        "res-shared", "consumer-A", null, null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null),
                evt("e-mc-4", LifecycleEventType.RESULT_CONSUMED, t0.plusMillis(40), "order-svc", producerOp, "POST /orders",
                        "res-shared", "consumer-B", null, null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null),
                evt("e-mc-5", LifecycleEventType.MESSAGE_PUBLISHED, t0.plusMillis(50), "order-svc", producerOp, "POST /orders",
                        null, null, null, msgId, null, "orders.created", null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null),
                evt("e-mc-6", LifecycleEventType.OPERATION_COMPLETED, t0.plusMillis(60), "order-svc", producerOp, "POST /orders",
                        null, null, null, null, null, null, null, false, 60L, 20L, null, null, null, null, null, null, null, null, null, null, null, null),
                // Downstream async consumer correlated by msgId
                evt("e-mc-7", LifecycleEventType.OPERATION_STARTED, t0.plusMillis(80), "notify-svc", consumerOp, "CONSUME orders.created",
                        null, null, null, msgId, null, null, null, false, null, 0L, null, null, null, null, null, null, null, null, null, null, null, null),
                evt("e-mc-8", LifecycleEventType.MESSAGE_CONSUMED, t0.plusMillis(85), "notify-svc", consumerOp, "CONSUME orders.created",
                        null, null, null, msgId, null, "orders.created", null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null),
                evt("e-mc-9", LifecycleEventType.OPERATION_COMPLETED, t0.plusMillis(110), "notify-svc", consumerOp, "CONSUME orders.created",
                        null, null, null, null, null, null, null, false, 30L, 10L, null, null, null, null, null, null, null, null, null, null, null, null)
        ));

        // 2. GL-RULE-002 (Duplicate Computation): 3 identical equivalenceKey + same dataVersion => MUST FLAG
        for (int i = 0; i < 3; i++) {
            String op = "op-dup-" + i;
            ingest(apiKey, List.of(
                    evt("e-dup-s-" + i, LifecycleEventType.OPERATION_STARTED, t0.plusMillis(i * 100L), "pricing-svc", op, "GET /pricing",
                            null, null, null, null, null, null, null, false, null, 0L, "pricing:IN:electronics", "v1", null, null, null, null, null, null, null, null, null, null),
                    evt("e-dup-c-" + i, LifecycleEventType.OPERATION_COMPLETED, t0.plusMillis(i * 100L + 80), "pricing-svc", op, "GET /pricing",
                            null, null, null, null, null, null, null, false, 80L, 60L, "pricing:IN:electronics", "v1", null, null, null, null, null, null, null, null, null, null)
            ));
        }
        // FP Control for GL-RULE-002: 3 runs with DIFFERENT dataVersion => MUST NOT FLAG
        for (int i = 0; i < 3; i++) {
            String op = "op-dup-fp-" + i;
            ingest(apiKey, List.of(
                    evt("e-dupfp-s-" + i, LifecycleEventType.OPERATION_STARTED, t0.plusMillis(i * 100L), "pricing-svc", op, "GET /pricing-changing",
                            null, null, null, null, null, null, null, false, null, 0L, "pricing:changing", "v" + i, null, null, null, null, null, null, null, null, null, null),
                    evt("e-dupfp-c-" + i, LifecycleEventType.OPERATION_COMPLETED, t0.plusMillis(i * 100L + 80), "pricing-svc", op, "GET /pricing-changing",
                            null, null, null, null, null, null, null, false, 80L, 60L, "pricing:changing", "v" + i, null, null, null, null, null, null, null, null, null, null)
            ));
        }

        // 3. GL-RULE-003 (Orphan Background Job) + Compensation Job FP Control
        ingest(apiKey, List.of(
                evt("e-job-1", LifecycleEventType.BACKGROUND_JOB_REGISTERED, t0, "reco-worker", "op-job-origin", "POST /orders",
                        null, null, "job-orphan-1", null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, false, null, null),
                evt("e-job-2", LifecycleEventType.BACKGROUND_JOB_INVALIDATED, t0.plusMillis(50), "reco-worker", "op-job-origin", "POST /orders",
                        null, null, "job-orphan-1", null, null, null, "ORDER_CANCELLED", false, null, null, null, null, null, null, null, null, null, null, null, false, null, null),
                evt("e-job-3", LifecycleEventType.BACKGROUND_JOB_STARTED, t0.plusMillis(100), "reco-worker", "op-job-exec", "JOB recommendations",
                        null, null, "job-orphan-1", null, null, null, null, false, null, 0L, null, null, null, null, null, null, null, null, null, false, null, null),
                evt("e-job-4", LifecycleEventType.BACKGROUND_JOB_COMPLETED, t0.plusMillis(400), "reco-worker", "op-job-exec", "JOB recommendations",
                        null, null, "job-orphan-1", null, null, null, null, false, 300L, 250L, null, null, null, null, null, null, null, null, null, false, null, null),
                // FP Control: compensation job MUST NOT be flagged
                evt("e-comp-1", LifecycleEventType.BACKGROUND_JOB_REGISTERED, t0, "refund-worker", "op-comp-origin", "POST /orders",
                        null, null, "job-refund-1", null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, true, null, null),
                evt("e-comp-2", LifecycleEventType.BACKGROUND_JOB_INVALIDATED, t0.plusMillis(50), "refund-worker", "op-comp-origin", "POST /orders",
                        null, null, "job-refund-1", null, null, null, "ORDER_CANCELLED", false, null, null, null, null, null, null, null, null, null, null, null, true, null, null),
                evt("e-comp-3", LifecycleEventType.BACKGROUND_JOB_STARTED, t0.plusMillis(100), "refund-worker", "op-comp-exec", "JOB refund-ledger",
                        null, null, "job-refund-1", null, null, null, null, true, null, 0L, null, null, null, null, null, null, null, null, null, true, null, null),
                evt("e-comp-4", LifecycleEventType.BACKGROUND_JOB_COMPLETED, t0.plusMillis(300), "refund-worker", "op-comp-exec", "JOB refund-ledger",
                        null, null, "job-refund-1", null, null, null, null, true, 200L, 120L, null, null, null, null, null, null, null, null, null, true, null, null)
        ));

        // 4. GL-RULE-004 (Cache Waste) + Accessed Cache FP Control
        ingest(apiKey, List.of(
                evt("e-cache-1", LifecycleEventType.CACHE_INSERTED, t0, "catalog-svc", "op-cache-waste", "WARM /catalog",
                        null, null, null, null, null, "unused:blob:1", null, false, 180L, null, null, null, null, 60000L, 2_097_152L, null, null, null, null, null, null, null),
                evt("e-cache-2", LifecycleEventType.CACHE_EXPIRED, t0.plusMillis(500), "catalog-svc", "op-cache-waste", "WARM /catalog",
                        null, null, null, null, null, "unused:blob:1", "TTL_EXPIRED", false, null, null, null, null, null, null, null, null, null, null, null, null, null, null),
                // FP Control: accessed cache entry MUST NOT be flagged
                evt("e-cache-fp1", LifecycleEventType.CACHE_INSERTED, t0, "catalog-svc", "op-cache-ok", "WARM /catalog-ok",
                        null, null, null, null, null, "used:blob:2", null, false, 180L, null, null, null, null, 60000L, 2_097_152L, null, null, null, null, null, null, null),
                new LifecycleEventV1("1.0", "e-cache-fp2", LifecycleEventType.CACHE_ACCESSED, t0.plusMillis(100), "catalog-svc", "op-cache-ok", "WARM /catalog-ok",
                        null, null, null, null, null, null, null, null, "used:blob:2", null, false, null, null, null, Map.of("cache.hit", "true")),
                evt("e-cache-fp3", LifecycleEventType.CACHE_EXPIRED, t0.plusMillis(500), "catalog-svc", "op-cache-ok", "WARM /catalog-ok",
                        null, null, null, null, null, "used:blob:2", "TTL_EXPIRED", false, null, null, null, null, null, null, null, null, null, null, null, null, null, null)
        ));

        // 5. GL-RULE-005 (Database Result Waste) + Write Query FP Control
        List<LifecycleEventV1> dbEvents = new ArrayList<>();
        dbEvents.add(evt("e-db-1", LifecycleEventType.QUERY_EXECUTED, t0, "search-svc", "op-db-discard", "GET /search",
                null, null, null, null, null, null, null, false, 220L, null, null, null, null, null, null,
                "SELECT * FROM products WHERE category = ?", 1200, 0, false, null, null, true));
        // Write query FP control (writeOperation=true) -> MUST NOT FLAG
        dbEvents.add(evt("e-db-fp", LifecycleEventType.QUERY_EXECUTED, t0, "search-svc", "op-db-write", "POST /audit",
                null, null, null, null, null, null, null, false, 250L, null, null, null, null, null, null,
                "INSERT INTO search_audit VALUES (?)", 1, 0, true, null, null, true));
        ingest(apiKey, dbEvents);

        // 6. GL-RULE-006 (Retry Waste) + Single Transient Retry FP Control
        ingest(apiKey, List.of(
                evt("e-ret-1", LifecycleEventType.OPERATION_STARTED, t0, "pay-svc", "op-pay-1", "POST /pay",
                        null, null, null, null, "idem-pay-99", null, null, false, null, 0L, null, null, 0, null, null, null, null, null, null, null, null, null),
                evt("e-ret-2", LifecycleEventType.OUTCOME_ACHIEVED, t0.plusMillis(40), "pay-svc", "op-pay-1", "POST /pay",
                        "pay-99", null, null, null, "idem-pay-99", null, null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null),
                evt("e-ret-3", LifecycleEventType.OPERATION_COMPLETED, t0.plusMillis(50), "pay-svc", "op-pay-1", "POST /pay",
                        null, null, null, null, "idem-pay-99", null, null, false, 50L, 20L, null, null, null, null, null, null, null, null, null, null, null, null),
                // Post-success duplicate retry => MUST FLAG
                evt("e-ret-4", LifecycleEventType.OPERATION_STARTED, t0.plusMillis(90), "pay-svc", "op-pay-2", "POST /pay",
                        null, null, null, null, "idem-pay-99", null, null, false, null, 0L, null, null, 1, null, null, null, null, null, null, null, null, null),
                evt("e-ret-5", LifecycleEventType.OPERATION_RETRIED, t0.plusMillis(95), "pay-svc", "op-pay-2", "POST /pay",
                        null, null, null, null, "idem-pay-99", null, "TIMEOUT", false, 5L, 2L, null, null, 1, null, null, null, null, null, null, null, null, null),
                // Legitimate single transient retry (no prior success, attempt #1) => MUST NOT FLAG
                evt("e-ret-fp1", LifecycleEventType.OPERATION_STARTED, t0.plusMillis(120), "inv-svc", "op-inv-1", "GET /inv",
                        null, null, null, null, "idem-inv-1", null, null, false, null, 0L, null, null, 1, null, null, null, null, null, null, null, null, null),
                evt("e-ret-fp2", LifecycleEventType.OPERATION_RETRIED, t0.plusMillis(125), "inv-svc", "op-inv-1", "GET /inv",
                        null, null, null, null, "idem-inv-1", null, "RESET", false, 5L, 2L, null, null, 1, null, null, null, null, null, null, null, null, null)
        ));

        // Verify ALL 5 new rules fired with ZERO false positives!
        JsonNode findings = objectMapper.readTree(mockMvc.perform(get("/api/v1/findings?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        Set<String> triggeredRules = new HashSet<>();
        for (JsonNode f : findings) {
            triggeredRules.add(f.get("ruleId").asText());
            assertEquals("CONFIRMED", f.get("confidence").asText(), "Expected CONFIRMED for " + f.get("ruleId"));
        }

        assertEquals(Set.of("GL-RULE-002", "GL-RULE-003", "GL-RULE-004", "GL-RULE-005", "GL-RULE-006"), triggeredRules);
        assertEquals(5, findings.size(), "Exactly 5 true-positive findings expected; zero false positives allowed.");

        // Verify Intelligence APIs report real data
        JsonNode dbIntel = objectMapper.readTree(mockMvc.perform(get("/api/v1/intelligence/database?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(2, dbIntel.get("totalQueries").asInt());

        JsonNode cacheIntel = objectMapper.readTree(mockMvc.perform(get("/api/v1/intelligence/cache?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, cacheIntel.get("unusedExpirations").asInt());

        JsonNode jobIntel = objectMapper.readTree(mockMvc.perform(get("/api/v1/intelligence/jobs?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, jobIntel.get("orphanedJobs").asInt());
        assertEquals(1, jobIntel.get("compensationJobs").asInt());

        // Verify async message ancestry and multi-consumer tracking via /impact
        JsonNode comps = objectMapper.readTree(mockMvc.perform(get("/api/v1/computations?environmentId=" + envId + "&limit=50")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String producerCompId = null;
        for (JsonNode c : comps) {
            if (producerOp.equals(c.get("operationId").asText())) {
                producerCompId = c.get("id").asText();
                assertEquals(2, c.get("consumerCount").asInt());
                assertEquals("CONSUMED", c.get("lifecycleState").asText());
            }
        }
        assertTrue(producerCompId != null);
        JsonNode impact = objectMapper.readTree(mockMvc.perform(get("/api/v1/computations/" + producerCompId + "/impact")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, impact.get("downstream").size(), "Async message consumer must link downstream to producer.");
    }

    private void ingest(String apiKey, List<LifecycleEventV1> events) throws Exception {
        LifecycleBatchV1 batch = new LifecycleBatchV1("1.0", "ghostload-sdk-java", "0.2.0", 0L, events);
        mockMvc.perform(post("/api/v1/telemetry/lifecycle")
                        .header("X-Ghostload-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isOk());
    }

    private LifecycleEventV1 evt(
            String id, LifecycleEventType type, Instant ts, String svc, String opId, String opName,
            String resId, String consId, String jobId, String msgId, String idemKey, String resourceId,
            String reason, Boolean mandatory, Long durMs, Long cpuMs,
            String equivKey, String dataVer, Integer retryAttempt, Long cacheTtl, Long cacheBytes,
            String queryFp, Integer rowsRet, Integer rowsUsed, Boolean writeOp, Boolean compJob,
            Integer expectedConsumers, Boolean discardedResult) {
        return new LifecycleEventV1("1.0", id, type, ts, svc, opId, opName, null, null, null,
                resId, consId, jobId, msgId, idemKey, resourceId, reason, mandatory, durMs, cpuMs, null, Map.of(),
                equivKey, dataVer, retryAttempt, cacheTtl, cacheBytes, queryFp, rowsRet, rowsUsed, writeOp, compJob,
                expectedConsumers, discardedResult);
    }
}
