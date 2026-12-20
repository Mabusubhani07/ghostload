package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "generated_reports")
public class GeneratedReportEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "organization_id", nullable = false, length = 36) private String organizationId;
    @Column(name = "environment_id", nullable = false, length = 36) private String environmentId;
    @Column(name = "report_type", nullable = false, length = 48) private String reportType;
    @Column(nullable = false, length = 16) private String format;
    @Column(name = "generated_by_email", nullable = false, length = 255) private String generatedByEmail;
    @Column(name = "findings_included", nullable = false) private int findingsIncluded;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public GeneratedReportEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getReportType() { return reportType; }
    public void setReportType(String reportType) { this.reportType = reportType; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public String getGeneratedByEmail() { return generatedByEmail; }
    public void setGeneratedByEmail(String generatedByEmail) { this.generatedByEmail = generatedByEmail; }
    public int getFindingsIncluded() { return findingsIncluded; }
    public void setFindingsIncluded(int findingsIncluded) { this.findingsIncluded = findingsIncluded; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
