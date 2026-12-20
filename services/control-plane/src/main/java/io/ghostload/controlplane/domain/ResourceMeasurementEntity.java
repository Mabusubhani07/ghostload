package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "resource_measurements")
public class ResourceMeasurementEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "agent_id", length = 128)
    private String agentId;

    @Column(name = "service_name", nullable = false, length = 160)
    private String serviceName;

    @Column(name = "computation_id", length = 36)
    private String computationId;

    @Column(name = "measurement_type", nullable = false, length = 32)
    private String measurementType = "DIRECT";

    @Column(name = "cpu_core_seconds", nullable = false)
    private double cpuCoreSeconds;

    @Column(name = "memory_byte_seconds", nullable = false)
    private long memoryByteSeconds;

    @Column(name = "network_ingress_bytes", nullable = false)
    private long networkIngressBytes;

    @Column(name = "network_egress_bytes", nullable = false)
    private long networkEgressBytes;

    @Column(name = "disk_read_bytes", nullable = false)
    private long diskReadBytes;

    @Column(name = "disk_write_bytes", nullable = false)
    private long diskWriteBytes;

    @Column(name = "container_runtime_ms", nullable = false)
    private long containerRuntimeMs;

    @Column(name = "window_ms", nullable = false)
    private long windowMs = 10000L;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    public ResourceMeasurementEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getAgentId() { return agentId; }
    public void setAgentId(String agentId) { this.agentId = agentId; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getComputationId() { return computationId; }
    public void setComputationId(String computationId) { this.computationId = computationId; }
    public String getMeasurementType() { return measurementType; }
    public void setMeasurementType(String measurementType) { this.measurementType = measurementType; }
    public double getCpuCoreSeconds() { return cpuCoreSeconds; }
    public void setCpuCoreSeconds(double cpuCoreSeconds) { this.cpuCoreSeconds = cpuCoreSeconds; }
    public long getMemoryByteSeconds() { return memoryByteSeconds; }
    public void setMemoryByteSeconds(long memoryByteSeconds) { this.memoryByteSeconds = memoryByteSeconds; }
    public long getNetworkIngressBytes() { return networkIngressBytes; }
    public void setNetworkIngressBytes(long networkIngressBytes) { this.networkIngressBytes = networkIngressBytes; }
    public long getNetworkEgressBytes() { return networkEgressBytes; }
    public void setNetworkEgressBytes(long networkEgressBytes) { this.networkEgressBytes = networkEgressBytes; }
    public long getDiskReadBytes() { return diskReadBytes; }
    public void setDiskReadBytes(long diskReadBytes) { this.diskReadBytes = diskReadBytes; }
    public long getDiskWriteBytes() { return diskWriteBytes; }
    public void setDiskWriteBytes(long diskWriteBytes) { this.diskWriteBytes = diskWriteBytes; }
    public long getContainerRuntimeMs() { return containerRuntimeMs; }
    public void setContainerRuntimeMs(long containerRuntimeMs) { this.containerRuntimeMs = containerRuntimeMs; }
    public long getWindowMs() { return windowMs; }
    public void setWindowMs(long windowMs) { this.windowMs = windowMs; }
    public Instant getRecordedAt() { return recordedAt; }
    public void setRecordedAt(Instant recordedAt) { this.recordedAt = recordedAt; }
}
