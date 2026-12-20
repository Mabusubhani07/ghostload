package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "finding_evidence")
public class FindingEvidenceEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "finding_id", nullable = false, length = 36)
    private String findingId;

    @Column(name = "evidence_type", nullable = false, length = 48)
    private String evidenceType;

    @Column(name = "reference_id", nullable = false, length = 128)
    private String referenceId;

    @Column(nullable = false, length = 500)
    private String summary;

    @Column(name = "payload_json", columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt;

    public FindingEvidenceEntity() {}

    public FindingEvidenceEntity(String id, String organizationId, String findingId, String evidenceType,
                                 String referenceId, String summary, String payloadJson, Instant observedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.findingId = findingId;
        this.evidenceType = evidenceType;
        this.referenceId = referenceId;
        this.summary = summary;
        this.payloadJson = payloadJson;
        this.observedAt = observedAt;
    }

    public String getId() { return id; }
    public String getOrganizationId() { return organizationId; }
    public String getFindingId() { return findingId; }
    public String getEvidenceType() { return evidenceType; }
    public String getReferenceId() { return referenceId; }
    public String getSummary() { return summary; }
    public String getPayloadJson() { return payloadJson; }
    public Instant getObservedAt() { return observedAt; }
}
