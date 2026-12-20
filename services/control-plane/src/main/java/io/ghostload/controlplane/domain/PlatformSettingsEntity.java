package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "platform_settings")
public class PlatformSettingsEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "organization_id", nullable = false, unique = true, length = 36) private String organizationId;
    @Column(name = "retention_days", nullable = false) private int retentionDays = 30;
    @Column(name = "observation_window_ms", nullable = false) private long observationWindowMs = 30000L;
    @Column(name = "abandoned_min_post_cancel_ms", nullable = false) private long abandonedMinPostCancelMs = 150L;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public PlatformSettingsEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public int getRetentionDays() { return retentionDays; }
    public void setRetentionDays(int retentionDays) { this.retentionDays = retentionDays; }
    public long getObservationWindowMs() { return observationWindowMs; }
    public void setObservationWindowMs(long observationWindowMs) { this.observationWindowMs = observationWindowMs; }
    public long getAbandonedMinPostCancelMs() { return abandonedMinPostCancelMs; }
    public void setAbandonedMinPostCancelMs(long abandonedMinPostCancelMs) { this.abandonedMinPostCancelMs = abandonedMinPostCancelMs; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
