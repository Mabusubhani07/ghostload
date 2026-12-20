package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "optimization_actions")
public class OptimizationActionEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "recommendation_id", length = 36)
    private String recommendationId;

    @Column(name = "finding_id", length = 36)
    private String findingId;

    @Column(name = "action_type", nullable = false, length = 64)
    private String actionType;

    @Column(name = "target_service", nullable = false, length = 160)
    private String targetService;

    @Column(name = "target_operation", nullable = false, length = 256)
    private String targetOperation;

    @Column(name = "dry_run", nullable = false)
    private boolean dryRun = true;

    @Column(name = "cancellation_contract_verified", nullable = false)
    private boolean cancellationContractVerified;

    @Column(nullable = false, length = 32)
    private String status = "PENDING_APPROVAL";

    @Column(name = "requested_by_email", nullable = false, length = 255)
    private String requestedByEmail;

    @Column(name = "approved_by_email", length = 255)
    private String approvedByEmail;

    @Column(name = "rollback_plan", nullable = false, columnDefinition = "TEXT")
    private String rollbackPlan;

    @Column(name = "execution_result_json", columnDefinition = "TEXT")
    private String executionResultJson;

    @Column(name = "baseline_avoidable_cpu_ms")
    private Long baselineAvoidableCpuMs;

    @Column(name = "post_action_avoidable_cpu_ms")
    private Long postActionAvoidableCpuMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "executed_at")
    private Instant executedAt;

    @Column(name = "rolled_back_at")
    private Instant rolledBackAt;

    public OptimizationActionEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getRecommendationId() { return recommendationId; }
    public void setRecommendationId(String recommendationId) { this.recommendationId = recommendationId; }
    public String getFindingId() { return findingId; }
    public void setFindingId(String findingId) { this.findingId = findingId; }
    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }
    public String getTargetService() { return targetService; }
    public void setTargetService(String targetService) { this.targetService = targetService; }
    public String getTargetOperation() { return targetOperation; }
    public void setTargetOperation(String targetOperation) { this.targetOperation = targetOperation; }
    public boolean isDryRun() { return dryRun; }
    public void setDryRun(boolean dryRun) { this.dryRun = dryRun; }
    public boolean isCancellationContractVerified() { return cancellationContractVerified; }
    public void setCancellationContractVerified(boolean cancellationContractVerified) { this.cancellationContractVerified = cancellationContractVerified; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRequestedByEmail() { return requestedByEmail; }
    public void setRequestedByEmail(String requestedByEmail) { this.requestedByEmail = requestedByEmail; }
    public String getApprovedByEmail() { return approvedByEmail; }
    public void setApprovedByEmail(String approvedByEmail) { this.approvedByEmail = approvedByEmail; }
    public String getRollbackPlan() { return rollbackPlan; }
    public void setRollbackPlan(String rollbackPlan) { this.rollbackPlan = rollbackPlan; }
    public String getExecutionResultJson() { return executionResultJson; }
    public void setExecutionResultJson(String executionResultJson) { this.executionResultJson = executionResultJson; }
    public Long getBaselineAvoidableCpuMs() { return baselineAvoidableCpuMs; }
    public void setBaselineAvoidableCpuMs(Long baselineAvoidableCpuMs) { this.baselineAvoidableCpuMs = baselineAvoidableCpuMs; }
    public Long getPostActionAvoidableCpuMs() { return postActionAvoidableCpuMs; }
    public void setPostActionAvoidableCpuMs(Long postActionAvoidableCpuMs) { this.postActionAvoidableCpuMs = postActionAvoidableCpuMs; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getExecutedAt() { return executedAt; }
    public void setExecutedAt(Instant executedAt) { this.executedAt = executedAt; }
    public Instant getRolledBackAt() { return rolledBackAt; }
    public void setRolledBackAt(Instant rolledBackAt) { this.rolledBackAt = rolledBackAt; }
}
