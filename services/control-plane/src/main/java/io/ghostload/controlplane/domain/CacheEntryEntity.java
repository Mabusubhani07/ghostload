package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "cache_entries")
public class CacheEntryEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "computation_id", length = 36)
    private String computationId;

    @Column(name = "service_name", nullable = false, length = 160)
    private String serviceName;

    @Column(name = "cache_key", nullable = false, length = 192)
    private String cacheKey;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "ttl_ms", nullable = false)
    private long ttlMs;

    @Column(name = "fill_cost_ms", nullable = false)
    private long fillCostMs;

    @Column(name = "access_count", nullable = false)
    private long accessCount;

    @Column(name = "hit_count", nullable = false)
    private long hitCount;

    @Column(name = "miss_count", nullable = false)
    private long missCount;

    @Column(name = "expired_unused", nullable = false)
    private boolean expiredUnused;

    @Column(name = "expiry_reason", length = 256)
    private String expiryReason;

    @Column(name = "inserted_at", nullable = false)
    private Instant insertedAt;

    @Column(name = "last_accessed_at")
    private Instant lastAccessedAt;

    @Column(name = "expired_at")
    private Instant expiredAt;

    public CacheEntryEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getComputationId() { return computationId; }
    public void setComputationId(String computationId) { this.computationId = computationId; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getCacheKey() { return cacheKey; }
    public void setCacheKey(String cacheKey) { this.cacheKey = cacheKey; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public long getTtlMs() { return ttlMs; }
    public void setTtlMs(long ttlMs) { this.ttlMs = ttlMs; }
    public long getFillCostMs() { return fillCostMs; }
    public void setFillCostMs(long fillCostMs) { this.fillCostMs = fillCostMs; }
    public long getAccessCount() { return accessCount; }
    public void setAccessCount(long accessCount) { this.accessCount = accessCount; }
    public long getHitCount() { return hitCount; }
    public void setHitCount(long hitCount) { this.hitCount = hitCount; }
    public long getMissCount() { return missCount; }
    public void setMissCount(long missCount) { this.missCount = missCount; }
    public boolean isExpiredUnused() { return expiredUnused; }
    public void setExpiredUnused(boolean expiredUnused) { this.expiredUnused = expiredUnused; }
    public String getExpiryReason() { return expiryReason; }
    public void setExpiryReason(String expiryReason) { this.expiryReason = expiryReason; }
    public Instant getInsertedAt() { return insertedAt; }
    public void setInsertedAt(Instant insertedAt) { this.insertedAt = insertedAt; }
    public Instant getLastAccessedAt() { return lastAccessedAt; }
    public void setLastAccessedAt(Instant lastAccessedAt) { this.lastAccessedAt = lastAccessedAt; }
    public Instant getExpiredAt() { return expiredAt; }
    public void setExpiredAt(Instant expiredAt) { this.expiredAt = expiredAt; }
}
