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

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantIsolationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void organizationBCannotAccessOrganizationAResources() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        // Register Org A
        MvcResult regA = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "alice-" + suffix + "@org-a.local",
                                "fullName", "Alice OrgA",
                                "password", "StrongPass!123",
                                "organizationName", "Org Alpha"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode jsonA = objectMapper.readTree(regA.getResponse().getContentAsString());
        String jwtA = jsonA.get("accessToken").asText();
        String orgA = jsonA.get("defaultOrganizationId").asText();

        // Register Org B
        MvcResult regB = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "bob-" + suffix + "@org-b.local",
                                "fullName", "Bob OrgB",
                                "password", "StrongPass!123",
                                "organizationName", "Org Beta"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String jwtB = objectMapper.readTree(regB.getResponse().getContentAsString()).get("accessToken").asText();

        // Org A creates a project and environment
        String projA = objectMapper.readTree(mockMvc.perform(post("/api/v1/organizations/" + orgA + "/projects")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Alpha Payments", "description", "Private"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        String envA = objectMapper.readTree(mockMvc.perform(post("/api/v1/projects/" + projA + "/environments")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "prod", "envType", "PRODUCTION", "workloadLab", false))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Org B must be denied across every endpoint targeting Org A
        mockMvc.perform(get("/api/v1/organizations/" + orgA + "/projects").header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/overview?environmentId=" + envA).header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/computations?environmentId=" + envA).header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/findings?environmentId=" + envA).header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/environments/" + envA + "/credentials").header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/audit?organizationId=" + orgA).header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
    }
}
