package io.ghostload.controlplane;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase7BenchmarkLaboratoryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void executesReproducibleBaselineAndOptimizedBenchmarksWithIndependentGroundTruth() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        JsonNode reg = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "p7-" + suffix + "@ghostload.local",
                                "fullName", "Perf Engineer",
                                "password", "StrongPass!123",
                                "organizationName", "Phase7 Benchmark Org"
                        ))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String jwt = reg.get("accessToken").asText();
        String orgId = reg.get("defaultOrganizationId").asText();

        String projId = objectMapper.readTree(mockMvc.perform(post("/api/v1/organizations/" + orgId + "/projects")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "E-Com Lab", "description", "Benchmark"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String envId = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projId + "/environments")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "bench-lab", "envType", "LAB", "workloadLab", true))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        // 1. Run BASELINE (6 waste cases + 5 false-positive controls across 11 services)
        JsonNode baseline = objectMapper.readTree(mockMvc.perform(post("/api/v1/benchmarks/run?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("mode", "BASELINE", "seed", 101))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        assertEquals(11, baseline.get("scenariosExecuted").asInt());
        assertEquals(6, baseline.get("truePositives").asInt());
        assertEquals(0, baseline.get("falsePositives").asInt());
        assertEquals(0, baseline.get("falseNegatives").asInt());
        assertEquals(5, baseline.get("trueNegatives").asInt());
        assertEquals(1.0, baseline.get("precisionScore").asDouble(), 0.001);
        assertEquals(1.0, baseline.get("recallScore").asDouble(), 0.001);
        assertEquals(1.0, baseline.get("f1Score").asDouble(), 0.001);
        assertTrue(baseline.get("avoidableCpuMs").asLong() > 0);

        // 2. Run OPTIMIZED with the exact same seed (all 11 services optimized -> 0 waste, 0 false positives)
        JsonNode optimized = objectMapper.readTree(mockMvc.perform(post("/api/v1/benchmarks/run?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("mode", "OPTIMIZED", "seed", 101))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        assertEquals(0, optimized.get("falsePositives").asInt());
        assertEquals(11, optimized.get("trueNegatives").asInt());
        assertEquals(0L, optimized.get("avoidableCpuMs").asLong());
        assertTrue(optimized.get("totalMeasuredCpuMs").asLong() < baseline.get("totalMeasuredCpuMs").asLong());
    }
}
