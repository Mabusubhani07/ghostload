package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.domain.AgentEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.ResourceMeasurementEntity;
import io.ghostload.controlplane.repository.AgentRepository;
import io.ghostload.controlplane.repository.ResourceMeasurementRepository;
import io.ghostload.controlplane.service.ResourceAttributionEngine;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AgentController {

    private final AgentRepository agentRepository;
    private final ResourceMeasurementRepository measurementRepository;
    private final ResourceAttributionEngine attributionEngine;
    private final TenantAccessService tenantAccessService;

    public AgentController(AgentRepository agentRepository,
                           ResourceMeasurementRepository measurementRepository,
                           ResourceAttributionEngine attributionEngine,
                           TenantAccessService tenantAccessService) {
        this.agentRepository = agentRepository;
        this.measurementRepository = measurementRepository;
        this.attributionEngine = attributionEngine;
        this.tenantAccessService = tenantAccessService;
    }

    public record HeartbeatRequest(
            String agentId, String hostname, String serviceName, String agentVersion,
            String osName, String arch, Integer cpuCores, Long memoryLimitBytes,
            Double cpuUtilization, Long memoryUsedBytes, Long droppedTelemetryCount
    ) {}

    public record ResourceSampleRequest(
            String agentId, String serviceName, String computationId, String measurementType,
            Double cpuCoreSeconds, Long memoryByteSeconds, Long networkIngressBytes,
            Long networkEgressBytes, Long diskReadBytes, Long diskWriteBytes,
            Long containerRuntimeMs, Long windowMs, Instant recordedAt
    ) {}

    public record ResourceBatchRequest(List<ResourceSampleRequest> measurements) {}

    @PostMapping("/telemetry/agents/heartbeat")
    public Map<String, Object> heartbeat(@AuthenticationPrincipal IngestionPrincipal principal,
                                         @RequestBody HeartbeatRequest req) {
        Instant now = Instant.now();
        String aid = (req.agentId() != null && !req.agentId().isBlank()) ? req.agentId() : "agent-" + req.hostname();
        AgentEntity agent = agentRepository.findByEnvironmentIdAndAgentId(principal.environmentId(), aid)
                .orElseGet(() -> {
                    AgentEntity a = new AgentEntity();
                    a.setId(UUID.randomUUID().toString());
                    a.setOrganizationId(principal.organizationId());
                    a.setProjectId(principal.projectId());
                    a.setEnvironmentId(principal.environmentId());
                    a.setAgentId(aid);
                    a.setFirstSeenAt(now);
                    return a;
                });

        agent.setHostname(req.hostname() != null ? req.hostname() : "unknown-host");
        agent.setServiceName(req.serviceName());
        agent.setAgentVersion(req.agentVersion() != null ? req.agentVersion() : "0.4.0");
        agent.setOsName(req.osName());
        agent.setArch(req.arch());
        agent.setCpuCores(req.cpuCores());
        agent.setMemoryLimitBytes(req.memoryLimitBytes());
        agent.setLastCpuUtilization(req.cpuUtilization());
        agent.setLastMemoryUsedBytes(req.memoryUsedBytes());
        if (req.droppedTelemetryCount() != null) agent.setDroppedTelemetryCount(req.droppedTelemetryCount());
        agent.setStatus("ONLINE");
        agent.setLastHeartbeatAt(now);
        agentRepository.save(agent);

        return Map.of("status", "ACCEPTED", "agentId", agent.getAgentId(), "serverTime", now.toString());
    }

    @PostMapping("/telemetry/resources")
    public Map<String, Object> ingestResources(@AuthenticationPrincipal IngestionPrincipal principal,
                                               @RequestBody ResourceBatchRequest batch) {
        int accepted = 0;
        if (batch != null && batch.measurements() != null) {
            Instant now = Instant.now();
            for (ResourceSampleRequest m : batch.measurements()) {
                ResourceMeasurementEntity entity = new ResourceMeasurementEntity();
                entity.setId(UUID.randomUUID().toString());
                entity.setOrganizationId(principal.organizationId());
                entity.setEnvironmentId(principal.environmentId());
                entity.setAgentId(m.agentId());
                entity.setServiceName(m.serviceName() != null ? m.serviceName() : "host-node");
                entity.setComputationId(m.computationId());
                entity.setMeasurementType(m.measurementType() != null ? m.measurementType() : "DIRECT");
                entity.setCpuCoreSeconds(m.cpuCoreSeconds() != null ? m.cpuCoreSeconds() : 0.0);
                entity.setMemoryByteSeconds(m.memoryByteSeconds() != null ? m.memoryByteSeconds() : 0L);
                entity.setNetworkIngressBytes(m.networkIngressBytes() != null ? m.networkIngressBytes() : 0L);
                entity.setNetworkEgressBytes(m.networkEgressBytes() != null ? m.networkEgressBytes() : 0L);
                entity.setDiskReadBytes(m.diskReadBytes() != null ? m.diskReadBytes() : 0L);
                entity.setDiskWriteBytes(m.diskWriteBytes() != null ? m.diskWriteBytes() : 0L);
                entity.setContainerRuntimeMs(m.containerRuntimeMs() != null ? m.containerRuntimeMs() : 0L);
                entity.setWindowMs(m.windowMs() != null && m.windowMs() > 0 ? m.windowMs() : 10_000L);
                entity.setRecordedAt(m.recordedAt() != null ? m.recordedAt() : now);
                measurementRepository.save(entity);
                accepted++;
            }
        }
        return Map.of("accepted", accepted);
    }

    @GetMapping("/agents")
    public List<AgentEntity> listAgents(@AuthenticationPrincipal AuthenticatedUser user,
                                        @RequestParam String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return agentRepository.findByOrganizationIdAndEnvironmentIdOrderByLastHeartbeatAtDesc(
                env.getOrganizationId(), env.getId());
    }

    @GetMapping("/resources/attribution")
    public Map<String, Object> resourceAttribution(@AuthenticationPrincipal AuthenticatedUser user,
                                                   @RequestParam String environmentId) {
        return attributionEngine.getResourceAttribution(user, environmentId);
    }
}
