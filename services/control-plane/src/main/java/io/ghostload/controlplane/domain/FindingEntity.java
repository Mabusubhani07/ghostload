package io.ghostload.controlplane.domain;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.contracts.v1.FindingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "findings")
public class FindingEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "project_id", nullable = false, length = 36)
    private String projectId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "computation_id", nullable = false, length = 36)
    private String computationId;

    @Column(nullable = false, length = 192)
    private String fingerprint;

    @Column(name = "rule_id", nullable = false, length = 64)
    private String ruleId;

    @Column(name = "rule_version", nullable = false, length = 32)
    private String ruleVersion;

    @Column(nullable = false, length = 64)
    private String category;

    @Column(nullable = false, length = 256)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(name = "service_name", nullable = false, length = 160)
    private String serviceName;

    @Column(name = "operation_name", nullable = false, length = 256)
    private String operationName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private FindingSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FindingConfidence confidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FindingStatus status = FindingStatus.OPEN;

    @Column(name = "occurrence_count", nullable = false)
    private long occurrenceCount = 1;

    @Column(name = "post_cancel_duration_ms")
    private Long postCancelDurationMs;

    @Column(name = "avoidable_cpu_ms")
    private Long avoidableCpuMs;

    @Column(name = "telemetry_completeness", nullable = false, length = 32)
    private String telemetryCompleteness;

    @Column(name = "alternative_explanations", columnDefinition = "TEXT")
    private String alternativeExplanations;

    @Column(name = "suggested_remediation", columnDefinition = "TEXT")
    private String suggestedRemediation;

    @Column(name = "owner_user_id", length = 36)
    private String ownerUserId;

    @Column(name = "first_detected_at", nullable = false)
    private Instant firstDetectedAt;

    @Column(name = "last_detected_at", nullable = false)
    private Instant lastDetectedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public FindingEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getComputationId() { return computationId; }
    public void setComputationId(String computationId) { this.computationId = computationId; }
    public String getFingerprint() { return fingerprint; }
    public void setFingerprint(String fingerprint) { this.fingerprint = fingerprint; }
    public String getRuleId() { return ruleId; }
    public void setRuleId(String ruleId) { this.ruleId = ruleId; }
    public String getRuleVersion() { return ruleVersion; }
    public void setRuleVersion(String ruleVersion) { this.ruleVersion = ruleVersion; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getOperationName() { return operationName; }
    public void setOperationName(String operationName) { this.operationName = operationName; }
    public FindingSeverity getSeverity() { return severity; }
    public void setSeverity(FindingSeverity severity) { this.severity = severity; }
    public FindingConfidence getConfidence() { return confidence; }
    public void setConfidence(FindingConfidence confidence) { this.confidence = confidence; }
    public FindingStatus getStatus() { return status; }
    public void setStatus(FindingStatus status) { this.status = status; }
    public long getOccurrenceCount() { return occurrenceCount; }
    public void setOccurrenceCount(long occurrenceCount) { this.occurrenceCount = occurrenceCount; }
    public Long getPostCancelDurationMs() { return postCancelDurationMs; }
    public void setPostCancelDurationMs(Long postCancelDurationMs) { this.postCancelDurationMs = postCancelDurationMs; }
    public Long getAvoidableCpuMs() { return avoidableCpuMs; }
    public void setAvoidableCpuMs(Long avoidableCpuMs) { this.avoidableCpuMs = avoidableCpuMs; }
    public String getTelemetryCompleteness() { return telemetryCompleteness; }
    public void setTelemetryCompleteness(String telemetryCompleteness) { this.telemetryCompleteness = telemetryCompleteness; }
    public String getAlternativeExplanations() { return alternativeExplanations; }
    public void setAlternativeExplanations(String alternativeExplanations) { this.alternativeExplanations = alternativeExplanations; }
    public String getSuggestedRemediation() { return suggestedRemediation; }
    public void setSuggestedRemediation(String suggestedRemediation) { this.suggestedRemediation = suggestedRemediation; }
    public String getOwnerUserId() { return ownerUserId; }
    public void setOwnerUserId(String ownerUserId) { this.ownerUserId = ownerUserId; }
    public Instant getFirstDetectedAt() { return firstDetectedAt; }
    public void setFirstDetectedAt(Instant firstDetectedAt) { this.firstDetectedAt = firstDetectedAt; }
    public Instant getLastDetectedAt() { return lastDetectedAt; }
    public void setLastDetectedAt(Instant lastDetectedAt) { this.lastDetectedAt = lastDetectedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
