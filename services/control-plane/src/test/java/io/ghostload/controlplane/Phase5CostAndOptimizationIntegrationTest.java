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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase5CostAndOptimizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void calculatesInrPricingGeneratesRecommendationsAndEnforcesControlledOptimizationSafeguards() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        JsonNode reg = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "p5-" + suffix + "@ghostload.local",
                                "fullName", "FinOps Lead",
                                "password", "StrongPass!123",
                                "organizationName", "Phase5 FinOps Org"
                        ))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String jwt = reg.get("accessToken").asText();
        String orgId = reg.get("defaultOrganizationId").asText();

        String projId = objectMapper.readTree(mockMvc.perform(post("/api/v1/organizations/" + orgId + "/projects")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Billing Core", "description", "Cost test"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String envId = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projId + "/environments")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "prod-in", "envType", "PRODUCTION", "workloadLab", false))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String apiKey = objectMapper.readTree(mockMvc.perform(post("/api/v1/environments/" + envId + "/credentials")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "p5-sdk"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("apiKey").asText();

        // Ingest an abandoned request with 3,600ms (0.001 core-hour) avoidable CPU so INR cost math is exact
        Instant t0 = Instant.now();
        LifecycleBatchV1 batch = new LifecycleBatchV1("1.0", "ghostload-sdk-java", "0.2.0", 0L, List.of(
                new LifecycleEventV1("1.0", "p5-e1", LifecycleEventType.OPERATION_STARTED, t0, "report-svc", "op-p5",
                        "GET /api/heavy-export", null, null, null, null, null, null, null, null, null, null, false, null, 0L, null, Map.of()),
                new LifecycleEventV1("1.0", "p5-e2", LifecycleEventType.OPERATION_CANCELLED, t0.plusMillis(200), "report-svc", "op-p5",
                        "GET /api/heavy-export", null, null, null, null, null, null, null, null, null, "CLIENT_DISCONNECTED", false, 200L, 400L, null, Map.of()),
                new LifecycleEventV1("1.0", "p5-e3", LifecycleEventType.RESULT_DISCARDED, t0.plusMillis(3990), "report-svc", "op-p5",
                        "GET /api/heavy-export", null, null, null, "res-p5", null, null, null, null, null, "CLIENT_GONE", false, null, null, null, Map.of()),
                new LifecycleEventV1("1.0", "p5-e4", LifecycleEventType.OPERATION_COMPLETED, t0.plusMillis(4000), "report-svc", "op-p5",
                        "GET /api/heavy-export", null, null, null, null, null, null, null, null, null, null, false, 4000L, 4000L, null, Map.of())
        ));
        mockMvc.perform(post("/api/v1/telemetry/lifecycle")
                        .header("X-Ghostload-Key", apiKey).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isOk());

        // Configure INR pricing: ₹10.0 / core-hour, 50% reclaimability
        mockMvc.perform(put("/api/v1/costs/pricing?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currency", "INR",
                                "cpuPerCoreHour", 10.0,
                                "memoryPerGibHour", 1.0,
                                "storagePerGibMonth", 8.0,
                                "networkEgressPerGib", 7.0,
                                "dbQueryPerHour", 20.0,
                                "reclaimabilityFactor", 0.50,
                                "notes", "India region on-demand INR pricing"
                        ))))
                .andExpect(status().isOk());

        // Verify exact cost math: avoidableCpu = 3600ms = 0.001 core-hr -> ₹0.01 avoidable -> ₹0.005 reclaimable
        JsonNode cost = objectMapper.readTree(mockMvc.perform(get("/api/v1/costs/summary?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals("INR", cost.get("currency").asText());
        assertEquals(0.01, cost.get("estimatedAvoidableCost").asDouble(), 0.0001);
        assertEquals(0.005, cost.get("potentialReclaimableSavings").asDouble(), 0.0001);

        // Verify automatic recommendation generation
        JsonNode recs = objectMapper.readTree(mockMvc.perform(get("/api/v1/recommendations?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, recs.size());
        String recId = recs.get(0).get("id").asText();
        String findingId = recs.get(0).get("findingId").asText();

        // Verify dry-run -> approve -> execute -> rollback lifecycle
        JsonNode staged = objectMapper.readTree(mockMvc.perform(post("/api/v1/optimizations?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recommendationId", recId,
                                "findingId", findingId,
                                "actionType", "REQUEST_CANCELLATION_PROPAGATION",
                                "targetService", "report-svc",
                                "targetOperation", "GET /api/heavy-export",
                                "dryRun", true,
                                "cancellationContractVerified", false,
                                "rollbackPlan", "Toggle cancellation flag off"
                        ))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String actionId = staged.get("id").asText();

        // Execution before approval must be rejected (409)
        mockMvc.perform(post("/api/v1/optimizations/" + actionId + "/execute").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isConflict());

        // Approve -> Execute dry run -> Rollback
        mockMvc.perform(post("/api/v1/optimizations/" + actionId + "/approve").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());
        JsonNode executed = objectMapper.readTree(mockMvc.perform(post("/api/v1/optimizations/" + actionId + "/execute")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals("DRY_RUN_COMPLETED", executed.get("status").asText());

        JsonNode rolledBack = objectMapper.readTree(mockMvc.perform(post("/api/v1/optimizations/" + actionId + "/rollback")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals("ROLLED_BACK", rolledBack.get("status").asText());

        // Live non-dry-run action must be BLOCKED while org is in OBSERVE mode
        JsonNode liveAction = objectMapper.readTree(mockMvc.perform(post("/api/v1/optimizations?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recommendationId", recId,
                                "findingId", findingId,
                                "actionType", "REQUEST_CANCELLATION_PROPAGATION",
                                "targetService", "report-svc",
                                "targetOperation", "GET /api/heavy-export",
                                "dryRun", false,
                                "cancellationContractVerified", true,
                                "rollbackPlan", "Revert"
                        ))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String liveId = liveAction.get("id").asText();
        mockMvc.perform(post("/api/v1/optimizations/" + liveId + "/approve").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/optimizations/" + liveId + "/execute").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isConflict()); // Blocked because default mode is OBSERVE!
        assertTrue(true);
    }
}
