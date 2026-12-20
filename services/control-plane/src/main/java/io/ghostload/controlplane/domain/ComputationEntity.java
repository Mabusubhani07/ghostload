package io.ghostload.controlplane.domain;

import io.ghostload.contracts.v1.ComputationState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "computations")
public class ComputationEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "project_id", nullable = false, length = 36)
    private String projectId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "operation_id", nullable = false, length = 128)
    private String operationId;

    @Column(name = "trace_id", length = 64)
    private String traceId;

    @Column(name = "root_span_id", length = 32)
    private String rootSpanId;

    @Column(name = "service_name", nullable = false, length = 160)
    private String serviceName;

    @Column(name = "operation_name", nullable = false, length = 256)
    private String operationName;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_state", nullable = false, length = 32)
    private ComputationState lifecycleState = ComputationState.CREATED;

    @Column(name = "mandatory_side_effect", nullable = false)
    private boolean mandatorySideEffect;

    @Column(name = "outcome_achieved", nullable = false)
    private boolean outcomeAchieved;

    @Column(nullable = false)
    private boolean consumed;

    @Column(nullable = false)
    private boolean discarded;

    @Column(name = "cancellation_reason", length = 256)
    private String cancellationReason;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "discarded_at")
    private Instant discardedAt;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "post_cancel_duration_ms")
    private Long postCancelDurationMs;

    @Column(name = "measured_cpu_ms")
    private Long measuredCpuMs;

    @Column(name = "post_cancel_cpu_ms")
    private Long postCancelCpuMs;

    @Column(name = "telemetry_completeness", nullable = false, length = 32)
    private String telemetryCompleteness = "PARTIAL";

    @Column(name = "equivalence_key", length = 192)
    private String equivalenceKey;

    @Column(name = "data_version", length = 96)
    private String dataVersion;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "retry_attempt", nullable = false)
    private int retryAttempt;

    @Column(name = "consumer_count", nullable = false)
    private int consumerCount;

    @Column(name = "parent_computation_id", length = 36)
    private String parentComputationId;

    @Column(name = "message_id", length = 128)
    private String messageId;

    @Column(name = "job_id", length = 128)
    private String jobId;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    @Column(name = "scheduled_task", nullable = false)
    private boolean scheduledTask;

    @Column(name = "allocated_bytes")
    private Long allocatedBytes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ComputationEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getOperationId() { return operationId; }
    public void setOperationId(String operationId) { this.operationId = operationId; }
    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }
    public String getRootSpanId() { return rootSpanId; }
    public void setRootSpanId(String rootSpanId) { this.rootSpanId = rootSpanId; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getOperationName() { return operationName; }
    public void setOperationName(String operationName) { this.operationName = operationName; }
    public ComputationState getLifecycleState() { return lifecycleState; }
    public void setLifecycleState(ComputationState lifecycleState) { this.lifecycleState = lifecycleState; }
    public boolean isMandatorySideEffect() { return mandatorySideEffect; }
    public void setMandatorySideEffect(boolean mandatorySideEffect) { this.mandatorySideEffect = mandatorySideEffect; }
    public boolean isOutcomeAchieved() { return outcomeAchieved; }
    public void setOutcomeAchieved(boolean outcomeAchieved) { this.outcomeAchieved = outcomeAchieved; }
    public boolean isConsumed() { return consumed; }
    public void setConsumed(boolean consumed) { this.consumed = consumed; }
    public boolean isDiscarded() { return discarded; }
    public void setDiscarded(boolean discarded) { this.discarded = discarded; }
    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(Instant cancelledAt) { this.cancelledAt = cancelledAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Instant getConsumedAt() { return consumedAt; }
    public void setConsumedAt(Instant consumedAt) { this.consumedAt = consumedAt; }
    public Instant getDiscardedAt() { return discardedAt; }
    public void setDiscardedAt(Instant discardedAt) { this.discardedAt = discardedAt; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public Long getPostCancelDurationMs() { return postCancelDurationMs; }
    public void setPostCancelDurationMs(Long postCancelDurationMs) { this.postCancelDurationMs = postCancelDurationMs; }
    public Long getMeasuredCpuMs() { return measuredCpuMs; }
    public void setMeasuredCpuMs(Long measuredCpuMs) { this.measuredCpuMs = measuredCpuMs; }
    public Long getPostCancelCpuMs() { return postCancelCpuMs; }
    public void setPostCancelCpuMs(Long postCancelCpuMs) { this.postCancelCpuMs = postCancelCpuMs; }
    public String getTelemetryCompleteness() { return telemetryCompleteness; }
    public void setTelemetryCompleteness(String telemetryCompleteness) { this.telemetryCompleteness = telemetryCompleteness; }
    public String getEquivalenceKey() { return equivalenceKey; }
    public void setEquivalenceKey(String equivalenceKey) { this.equivalenceKey = equivalenceKey; }
    public String getDataVersion() { return dataVersion; }
    public void setDataVersion(String dataVersion) { this.dataVersion = dataVersion; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public int getRetryAttempt() { return retryAttempt; }
    public void setRetryAttempt(int retryAttempt) { this.retryAttempt = retryAttempt; }
    public int getConsumerCount() { return consumerCount; }
    public void setConsumerCount(int consumerCount) { this.consumerCount = consumerCount; }
    public String getParentComputationId() { return parentComputationId; }
    public void setParentComputationId(String parentComputationId) { this.parentComputationId = parentComputationId; }
    public String getMessageId() { return messageId; }
    public void setMessageId(String messageId) { this.messageId = messageId; }
    public String getJobId() { return jobId; }
    public void setJobId(String jobId) { this.jobId = jobId; }
    public Instant getInvalidatedAt() { return invalidatedAt; }
    public void setInvalidatedAt(Instant invalidatedAt) { this.invalidatedAt = invalidatedAt; }
    public boolean isScheduledTask() { return scheduledTask; }
    public void setScheduledTask(boolean scheduledTask) { this.scheduledTask = scheduledTask; }
    public Long getAllocatedBytes() { return allocatedBytes; }
    public void setAllocatedBytes(Long allocatedBytes) { this.allocatedBytes = allocatedBytes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
