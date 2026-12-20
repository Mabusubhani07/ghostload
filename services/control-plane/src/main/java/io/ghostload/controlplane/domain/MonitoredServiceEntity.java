package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "monitored_services")
public class MonitoredServiceEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "project_id", nullable = false, length = 36)
    private String projectId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "service_name", nullable = false, length = 160)
    private String serviceName;

    @Column(name = "sdk_name", length = 80)
    private String sdkName;

    @Column(name = "sdk_version", length = 40)
    private String sdkVersion;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "total_operations", nullable = false)
    private long totalOperations;

    public MonitoredServiceEntity() {}

    public MonitoredServiceEntity(String id, String organizationId, String projectId, String environmentId,
                                  String serviceName, String sdkName, String sdkVersion, Instant now) {
        this.id = id;
        this.organizationId = organizationId;
        this.projectId = projectId;
        this.environmentId = environmentId;
        this.serviceName = serviceName;
        this.sdkName = sdkName;
        this.sdkVersion = sdkVersion;
        this.firstSeenAt = now;
        this.lastSeenAt = now;
        this.totalOperations = 0;
    }

    public String getId() { return id; }
    public String getOrganizationId() { return organizationId; }
    public String getProjectId() { return projectId; }
    public String getEnvironmentId() { return environmentId; }
    public String getServiceName() { return serviceName; }
    public String getSdkName() { return sdkName; }
    public void setSdkName(String sdkName) { this.sdkName = sdkName; }
    public String getSdkVersion() { return sdkVersion; }
    public void setSdkVersion(String sdkVersion) { this.sdkVersion = sdkVersion; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }
    public long getTotalOperations() { return totalOperations; }
    public void incrementOperations() { this.totalOperations++; }
}
