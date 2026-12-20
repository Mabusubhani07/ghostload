package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "agents")
public class AgentEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "project_id", nullable = false, length = 36)
    private String projectId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "agent_id", nullable = false, length = 128)
    private String agentId;

    @Column(nullable = false, length = 160)
    private String hostname;

    @Column(name = "service_name", length = 160)
    private String serviceName;

    @Column(name = "agent_version", nullable = false, length = 40)
    private String agentVersion;

    @Column(name = "os_name", length = 64)
    private String osName;

    @Column(length = 32)
    private String arch;

    @Column(name = "cpu_cores")
    private Integer cpuCores;

    @Column(name = "memory_limit_bytes")
    private Long memoryLimitBytes;

    @Column(nullable = false, length = 32)
    private String status = "ONLINE";

    @Column(name = "dropped_telemetry_count", nullable = false)
    private long droppedTelemetryCount;

    @Column(name = "last_cpu_utilization")
    private Double lastCpuUtilization;

    @Column(name = "last_memory_used_bytes")
    private Long lastMemoryUsedBytes;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "last_heartbeat_at", nullable = false)
    private Instant lastHeartbeatAt;

    public AgentEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getAgentId() { return agentId; }
    public void setAgentId(String agentId) { this.agentId = agentId; }
    public String getHostname() { return hostname; }
    public void setHostname(String hostname) { this.hostname = hostname; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getAgentVersion() { return agentVersion; }
    public void setAgentVersion(String agentVersion) { this.agentVersion = agentVersion; }
    public String getOsName() { return osName; }
    public void setOsName(String osName) { this.osName = osName; }
    public String getArch() { return arch; }
    public void setArch(String arch) { this.arch = arch; }
    public Integer getCpuCores() { return cpuCores; }
    public void setCpuCores(Integer cpuCores) { this.cpuCores = cpuCores; }
    public Long getMemoryLimitBytes() { return memoryLimitBytes; }
    public void setMemoryLimitBytes(Long memoryLimitBytes) { this.memoryLimitBytes = memoryLimitBytes; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getDroppedTelemetryCount() { return droppedTelemetryCount; }
    public void setDroppedTelemetryCount(long droppedTelemetryCount) { this.droppedTelemetryCount = droppedTelemetryCount; }
    public Double getLastCpuUtilization() { return lastCpuUtilization; }
    public void setLastCpuUtilization(Double lastCpuUtilization) { this.lastCpuUtilization = lastCpuUtilization; }
    public Long getLastMemoryUsedBytes() { return lastMemoryUsedBytes; }
    public void setLastMemoryUsedBytes(Long lastMemoryUsedBytes) { this.lastMemoryUsedBytes = lastMemoryUsedBytes; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public void setFirstSeenAt(Instant firstSeenAt) { this.firstSeenAt = firstSeenAt; }
    public Instant getLastHeartbeatAt() { return lastHeartbeatAt; }
    public void setLastHeartbeatAt(Instant lastHeartbeatAt) { this.lastHeartbeatAt = lastHeartbeatAt; }
}
