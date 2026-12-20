package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.AgentEntity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.AgentRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-009 (v1.0.0): Resource Overprovisioning Detector.
 * Evaluates registered agent CPU/memory allocations against observed utilization and suggests rightsizing with safety margin.
 */
@Component
public class ResourceOverprovisioningDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-009";
    public static final String RULE_VERSION = "1.0.0";
    private static final double UNDERUTILIZED_CPU_THRESHOLD = 0.15;
    private static final double UNDERUTILIZED_MEM_THRESHOLD = 0.20;

    private final AgentRepository agentRepository;

    public ResourceOverprovisioningDetector(AgentRepository agentRepository) {
        this.agentRepository = agentRepository;
    }

    @Override public String ruleId() { return RULE_ID; }
    @Override public String ruleVersion() { return RULE_VERSION; }
    @Override public String category() { return "RESOURCE_OVERPROVISIONING"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        List<AgentEntity> agents = agentRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastHeartbeatAtDesc(comp.getOrganizationId(), comp.getEnvironmentId());

        for (AgentEntity agent : agents) {
            if (agent.getServiceName() == null || !agent.getServiceName().equals(comp.getServiceName())) continue;
            if (agent.getCpuCores() == null || agent.getCpuCores() < 2) continue;

            boolean lowCpu = agent.getLastCpuUtilization() != null && agent.getLastCpuUtilization() < UNDERUTILIZED_CPU_THRESHOLD;
            boolean lowMem = agent.getMemoryLimitBytes() != null && agent.getMemoryLimitBytes() > 0
                    && agent.getLastMemoryUsedBytes() != null
                    && ((double) agent.getLastMemoryUsedBytes() / agent.getMemoryLimitBytes()) < UNDERUTILIZED_MEM_THRESHOLD;

            if (!lowCpu && !lowMem) continue;

            double cpuPct = agent.getLastCpuUtilization() != null ? agent.getLastCpuUtilization() * 100.0 : 0.0;
            int recommendedCores = Math.max(1, (int) Math.ceil(agent.getCpuCores() * Math.max(0.25, (agent.getLastCpuUtilization() != null ? agent.getLastCpuUtilization() : 0.1) * 1.35)));

            List<EvidenceItem> evidence = List.of(new EvidenceItem(
                    "AGENT_UTILIZATION_SNAPSHOT",
                    agent.getAgentId(),
                    String.format("Agent '%s' (%s) allocated %d cores, observed CPU=%.1f%%, memory=%d / %d bytes.",
                            agent.getAgentId(), agent.getHostname(), agent.getCpuCores(), cpuPct,
                            agent.getLastMemoryUsedBytes() != null ? agent.getLastMemoryUsedBytes() : 0L,
                            agent.getMemoryLimitBytes() != null ? agent.getMemoryLimitBytes() : 0L),
                    null,
                    agent.getLastHeartbeatAt()
            ));

            return Optional.of(new DetectionMatch(
                    RULE_ID + ":" + agent.getServiceName() + ":" + agent.getAgentId(),
                    String.format("Overprovisioned host/container '%s' (%.1f%% CPU on %d cores)", agent.getServiceName(), cpuPct, agent.getCpuCores()),
                    String.format("Service '%s' on host '%s' has %d allocated CPU cores with only %.1f%% observed utilization. Rightsizing to %d cores retains a 35%% headroom margin.",
                            agent.getServiceName(), agent.getHostname(), agent.getCpuCores(), cpuPct, recommendedCores),
                    FindingSeverity.MEDIUM,
                    FindingConfidence.HIGH_CONFIDENCE,
                    null,
                    null,
                    "Capacity may be intentionally reserved for bursty seasonal peaks, failover headroom, or JVM warm-up.",
                    "Validate against 30-day peak demand and SLO latency targets before reducing container CPU/memory requests to " + recommendedCores + " cores.",
                    evidence
            ));
        }
        return Optional.empty();
    }
}
