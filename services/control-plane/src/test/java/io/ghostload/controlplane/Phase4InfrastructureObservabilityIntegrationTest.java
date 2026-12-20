package io.ghostload.controlplane;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.service.ResourceAttributionEngine;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase4InfrastructureObservabilityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ResourceAttributionEngine attributionEngine;

    @Test
    void preventsDoubleCountingAcrossParentAndChildSpans() {
        TelemetrySpanEntity parent = new TelemetrySpanEntity();
        parent.setSpanId("span-parent");
        parent.setDurationMs(1000L);

        TelemetrySpanEntity child1 = new TelemetrySpanEntity();
        child1.setSpanId("span-child-1");
        child1.setParentSpanId("span-parent");
        child1.setDurationMs(400L);

        TelemetrySpanEntity child2 = new TelemetrySpanEntity();
        child2.setSpanId("span-child-2");
        child2.setParentSpanId("span-parent");
        child2.setDurationMs(350L);

        // Self time of parent = 1000 - (400 + 350) = 250ms; children = 400 + 350 = 750ms; total = 1000ms (NOT 1750ms!)
        long exclusive = attributionEngine.computeExclusiveSpanDurationMs(List.of(parent, child1, child2));
        assertEquals(1000L, exclusive);
    }

    @Test
    void ingestsAgentHeartbeatsResourcesAndBuildsObservedTopology() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        JsonNode reg = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "p4-" + suffix + "@ghostload.local",
                                "fullName", "Phase4 SRE",
                                "password", "StrongPass!123",
                                "organizationName", "Phase4 Infra Org"
                        ))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String jwt = reg.get("accessToken").asText();
        String orgId = reg.get("defaultOrganizationId").asText();

        String projId = objectMapper.readTree(mockMvc.perform(post("/api/v1/organizations/" + orgId + "/projects")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Infra Core", "description", "Agents"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String envId = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projId + "/environments")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "prod-eu", "envType", "PRODUCTION", "workloadLab", false))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String apiKey = objectMapper.readTree(mockMvc.perform(post("/api/v1/environments/" + envId + "/credentials")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "go-agent-key"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("apiKey").asText();

        // 1. Agent heartbeat
        mockMvc.perform(post("/api/v1/telemetry/agents/heartbeat")
                        .header("X-Ghostload-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "agentId", "go-agent-node-01",
                                "hostname", "k8s-worker-01",
                                "serviceName", "checkout-service",
                                "agentVersion", "0.4.0",
                                "osName", "linux",
                                "arch", "amd64",
                                "cpuCores", 8,
                                "cpuUtilization", 0.42,
                                "memoryUsedBytes", 536_870_912L,
                                "droppedTelemetryCount", 0L
                        ))))
                .andExpect(status().isOk());

        // 2. Direct resource measurement batch
        mockMvc.perform(post("/api/v1/telemetry/resources")
                        .header("X-Ghostload-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "measurements", List.of(Map.of(
                                        "agentId", "go-agent-node-01",
                                        "serviceName", "checkout-service",
                                        "measurementType", "DIRECT",
                                        "cpuCoreSeconds", 3.36,
                                        "memoryByteSeconds", 5_368_709_120L,
                                        "networkIngressBytes", 120_000L,
                                        "networkEgressBytes", 84_000L,
                                        "windowMs", 10_000L,
                                        "recordedAt", Instant.now().toString()
                                ))
                        ))))
                .andExpect(status().isOk());

        // 3. Verify agents & resource attribution endpoints
        JsonNode agents = objectMapper.readTree(mockMvc.perform(get("/api/v1/agents?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, agents.size());
        assertEquals("go-agent-node-01", agents.get(0).get("agentId").asText());

        JsonNode attr = objectMapper.readTree(mockMvc.perform(get("/api/v1/resources/attribution?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(3.36, attr.get("directAgentCpuCoreSeconds").asDouble(), 0.01);
        assertTrue(attr.get("doubleCountingProtection").asText().contains("ACTIVE"));
    }
}
