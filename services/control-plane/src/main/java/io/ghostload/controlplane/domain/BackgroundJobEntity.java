package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "background_jobs")
public class BackgroundJobEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "job_id", nullable = false, length = 128)
    private String jobId;

    @Column(name = "origin_computation_id", length = 36)
    private String originComputationId;

    @Column(name = "execution_computation_id", length = 36)
    private String executionComputationId;

    @Column(name = "service_name", nullable = false, length = 160)
    private String serviceName;

    @Column(name = "job_name", nullable = false, length = 256)
    private String jobName;

    @Column(nullable = false, length = 32)
    private String state = "SCHEDULED";

    @Column(name = "compensation_or_audit", nullable = false)
    private boolean compensationOrAudit;

    @Column(name = "invalidation_reason", length = 256)
    private String invalidationReason;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "cpu_time_ms")
    private Long cpuTimeMs;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public BackgroundJobEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getJobId() { return jobId; }
    public void setJobId(String jobId) { this.jobId = jobId; }
    public String getOriginComputationId() { return originComputationId; }
    public void setOriginComputationId(String originComputationId) { this.originComputationId = originComputationId; }
    public String getExecutionComputationId() { return executionComputationId; }
    public void setExecutionComputationId(String executionComputationId) { this.executionComputationId = executionComputationId; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getJobName() { return jobName; }
    public void setJobName(String jobName) { this.jobName = jobName; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public boolean isCompensationOrAudit() { return compensationOrAudit; }
    public void setCompensationOrAudit(boolean compensationOrAudit) { this.compensationOrAudit = compensationOrAudit; }
    public String getInvalidationReason() { return invalidationReason; }
    public void setInvalidationReason(String invalidationReason) { this.invalidationReason = invalidationReason; }
    public Instant getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(Instant scheduledAt) { this.scheduledAt = scheduledAt; }
    public Instant getInvalidatedAt() { return invalidatedAt; }
    public void setInvalidatedAt(Instant invalidatedAt) { this.invalidatedAt = invalidatedAt; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public Long getCpuTimeMs() { return cpuTimeMs; }
    public void setCpuTimeMs(Long cpuTimeMs) { this.cpuTimeMs = cpuTimeMs; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
