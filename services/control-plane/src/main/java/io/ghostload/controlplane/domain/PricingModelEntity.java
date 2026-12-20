package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "pricing_models")
public class PricingModelEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, unique = true, length = 36)
    private String environmentId;

    @Column(nullable = false, length = 12)
    private String currency = "USD";

    @Column(name = "cpu_per_core_hour", nullable = false)
    private double cpuPerCoreHour = 0.048;

    @Column(name = "memory_per_gib_hour", nullable = false)
    private double memoryPerGibHour = 0.006;

    @Column(name = "storage_per_gib_month", nullable = false)
    private double storagePerGibMonth = 0.10;

    @Column(name = "network_egress_per_gib", nullable = false)
    private double networkEgressPerGib = 0.09;

    @Column(name = "db_query_per_hour", nullable = false)
    private double dbQueryPerHour = 0.12;

    @Column(name = "reclaimability_factor", nullable = false)
    private double reclaimabilityFactor = 0.65;

    @Column(length = 500)
    private String notes;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public PricingModelEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public double getCpuPerCoreHour() { return cpuPerCoreHour; }
    public void setCpuPerCoreHour(double cpuPerCoreHour) { this.cpuPerCoreHour = cpuPerCoreHour; }
    public double getMemoryPerGibHour() { return memoryPerGibHour; }
    public void setMemoryPerGibHour(double memoryPerGibHour) { this.memoryPerGibHour = memoryPerGibHour; }
    public double getStoragePerGibMonth() { return storagePerGibMonth; }
    public void setStoragePerGibMonth(double storagePerGibMonth) { this.storagePerGibMonth = storagePerGibMonth; }
    public double getNetworkEgressPerGib() { return networkEgressPerGib; }
    public void setNetworkEgressPerGib(double networkEgressPerGib) { this.networkEgressPerGib = networkEgressPerGib; }
    public double getDbQueryPerHour() { return dbQueryPerHour; }
    public void setDbQueryPerHour(double dbQueryPerHour) { this.dbQueryPerHour = dbQueryPerHour; }
    public double getReclaimabilityFactor() { return reclaimabilityFactor; }
    public void setReclaimabilityFactor(double reclaimabilityFactor) { this.reclaimabilityFactor = reclaimabilityFactor; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
