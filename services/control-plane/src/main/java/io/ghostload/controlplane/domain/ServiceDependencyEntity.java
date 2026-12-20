package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "service_dependencies")
public class ServiceDependencyEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "source_service", nullable = false, length = 160)
    private String sourceService;

    @Column(name = "target_name", nullable = false, length = 160)
    private String targetName;

    @Column(name = "target_type", nullable = false, length = 48)
    private String targetType;

    @Column(name = "edge_kind", nullable = false, length = 48)
    private String edgeKind;

    @Column(name = "call_count", nullable = false)
    private long callCount = 1;

    @Column(name = "total_duration_ms", nullable = false)
    private long totalDurationMs;

    @Column(name = "last_observed_at", nullable = false)
    private Instant lastObservedAt;

    public ServiceDependencyEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getSourceService() { return sourceService; }
    public void setSourceService(String sourceService) { this.sourceService = sourceService; }
    public String getTargetName() { return targetName; }
    public void setTargetName(String targetName) { this.targetName = targetName; }
    public String getTargetType() { return targetType; }
    public void setTargetType(String targetType) { this.targetType = targetType; }
    public String getEdgeKind() { return edgeKind; }
    public void setEdgeKind(String edgeKind) { this.edgeKind = edgeKind; }
    public long getCallCount() { return callCount; }
    public void setCallCount(long callCount) { this.callCount = callCount; }
    public long getTotalDurationMs() { return totalDurationMs; }
    public void setTotalDurationMs(long totalDurationMs) { this.totalDurationMs = totalDurationMs; }
    public Instant getLastObservedAt() { return lastObservedAt; }
    public void setLastObservedAt(Instant lastObservedAt) { this.lastObservedAt = lastObservedAt; }
}
