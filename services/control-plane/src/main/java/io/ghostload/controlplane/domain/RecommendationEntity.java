package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "recommendations")
public class RecommendationEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "finding_id", nullable = false, unique = true, length = 36)
    private String findingId;

    @Column(name = "action_type", nullable = false, length = 64)
    private String actionType;

    @Column(nullable = false, length = 256)
    private String title;

    @Column(name = "root_cause", nullable = false, columnDefinition = "TEXT")
    private String rootCause;

    @Column(name = "technical_explanation", nullable = false, columnDefinition = "TEXT")
    private String technicalExplanation;

    @Column(name = "proposed_implementation", nullable = false, columnDefinition = "TEXT")
    private String proposedImplementation;

    @Column(name = "expected_impact", nullable = false, columnDefinition = "TEXT")
    private String expectedImpact;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String assumptions;

    @Column(name = "operational_risk", nullable = false, length = 24)
    private String operationalRisk;

    @Column(name = "validation_procedure", nullable = false, columnDefinition = "TEXT")
    private String validationProcedure;

    @Column(name = "rollback_procedure", nullable = false, columnDefinition = "TEXT")
    private String rollbackProcedure;

    @Column(nullable = false, length = 32)
    private String status = "PROPOSED";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public RecommendationEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getFindingId() { return findingId; }
    public void setFindingId(String findingId) { this.findingId = findingId; }
    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getRootCause() { return rootCause; }
    public void setRootCause(String rootCause) { this.rootCause = rootCause; }
    public String getTechnicalExplanation() { return technicalExplanation; }
    public void setTechnicalExplanation(String technicalExplanation) { this.technicalExplanation = technicalExplanation; }
    public String getProposedImplementation() { return proposedImplementation; }
    public void setProposedImplementation(String proposedImplementation) { this.proposedImplementation = proposedImplementation; }
    public String getExpectedImpact() { return expectedImpact; }
    public void setExpectedImpact(String expectedImpact) { this.expectedImpact = expectedImpact; }
    public String getAssumptions() { return assumptions; }
    public void setAssumptions(String assumptions) { this.assumptions = assumptions; }
    public String getOperationalRisk() { return operationalRisk; }
    public void setOperationalRisk(String operationalRisk) { this.operationalRisk = operationalRisk; }
    public String getValidationProcedure() { return validationProcedure; }
    public void setValidationProcedure(String validationProcedure) { this.validationProcedure = validationProcedure; }
    public String getRollbackProcedure() { return rollbackProcedure; }
    public void setRollbackProcedure(String rollbackProcedure) { this.rollbackProcedure = rollbackProcedure; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
