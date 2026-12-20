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
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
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
class Phase6EnterprisePlatformIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void exportsRealPdfCsvJsonReportsEvaluatesAlertsAndPersistsSettings() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        JsonNode reg = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "p6-" + suffix + "@ghostload.local",
                                "fullName", "Enterprise Admin",
                                "password", "StrongPass!123",
                                "organizationName", "Phase6 Enterprise Org"
                        ))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String jwt = reg.get("accessToken").asText();
        String orgId = reg.get("defaultOrganizationId").asText();

        String projId = objectMapper.readTree(mockMvc.perform(post("/api/v1/organizations/" + orgId + "/projects")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Enterprise App", "description", "Reports & Alerts"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        String envId = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projId + "/environments")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "prod", "envType", "PRODUCTION", "workloadLab", false))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();

        // 1. Export real PDF, CSV, and JSON reports directly from DB
        MvcResult pdfRes = mockMvc.perform(get("/api/v1/reports/export?environmentId=" + envId + "&format=pdf")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn();
        String pdfHeader = new String(pdfRes.getResponse().getContentAsByteArray(), 0, 8, StandardCharsets.US_ASCII);
        assertTrue(pdfHeader.startsWith("%PDF-1.4"), "Expected valid PDF 1.4 header");

        MvcResult csvRes = mockMvc.perform(get("/api/v1/reports/export?environmentId=" + envId + "&format=csv")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn();
        assertTrue(csvRes.getResponse().getContentAsString().startsWith("finding_id,rule_id"));

        MvcResult jsonRes = mockMvc.perform(get("/api/v1/reports/export?environmentId=" + envId + "&format=json")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn();
        assertTrue(jsonRes.getResponse().getContentAsString().contains("\"costSummary\""));

        // Verify report history recorded all 3 exports
        JsonNode history = objectMapper.readTree(mockMvc.perform(get("/api/v1/reports?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(3, history.size());

        // 2. Alerts: create rule, evaluate, acknowledge
        mockMvc.perform(post("/api/v1/alerts/rules?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Zero-Tolerance Findings Check",
                                "metricType", "OPEN_FINDINGS",
                                "thresholdValue", 0.0,
                                "severity", "MEDIUM"
                        ))))
                .andExpect(status().isCreated());

        JsonNode triggered = objectMapper.readTree(mockMvc.perform(post("/api/v1/alerts/evaluate?environmentId=" + envId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(1, triggered.size());
        String alertId = triggered.get(0).get("id").asText();

        JsonNode acked = objectMapper.readTree(mockMvc.perform(post("/api/v1/alerts/" + alertId + "/acknowledge")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals("ACKNOWLEDGED", acked.get("status").asText());

        // 3. Settings & Operating Mode
        JsonNode settings = objectMapper.readTree(mockMvc.perform(put("/api/v1/settings?organizationId=" + orgId)
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "retentionDays", 90,
                                "observationWindowMs", 45000,
                                "abandonedMinPostCancelMs", 200
                        ))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(90, settings.get("retentionDays").asInt());

        JsonNode modeChanged = objectMapper.readTree(mockMvc.perform(put("/api/v1/organizations/" + orgId + "/operating-mode")
                        .header("Authorization", "Bearer " + jwt).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("operatingMode", "RECOMMEND"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals("RECOMMEND", modeChanged.get("operatingMode").asText());
    }
}
