package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "alert_events")
public class AlertEventEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "organization_id", nullable = false, length = 36) private String organizationId;
    @Column(name = "environment_id", nullable = false, length = 36) private String environmentId;
    @Column(name = "alert_rule_id", nullable = false, length = 36) private String alertRuleId;
    @Column(nullable = false, length = 24) private String severity;
    @Column(nullable = false, length = 256) private String title;
    @Column(nullable = false, columnDefinition = "TEXT") private String message;
    @Column(nullable = false, length = 32) private String status = "OPEN";
    @Column(name = "acknowledged_by_email", length = 255) private String acknowledgedByEmail;
    @Column(name = "triggered_at", nullable = false) private Instant triggeredAt;
    @Column(name = "acknowledged_at") private Instant acknowledgedAt;

    public AlertEventEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getAlertRuleId() { return alertRuleId; }
    public void setAlertRuleId(String alertRuleId) { this.alertRuleId = alertRuleId; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getAcknowledgedByEmail() { return acknowledgedByEmail; }
    public void setAcknowledgedByEmail(String acknowledgedByEmail) { this.acknowledgedByEmail = acknowledgedByEmail; }
    public Instant getTriggeredAt() { return triggeredAt; }
    public void setTriggeredAt(Instant triggeredAt) { this.triggeredAt = triggeredAt; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }
}
