package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "computation_results")
public class ComputationResultEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "computation_id", nullable = false, length = 36)
    private String computationId;

    @Column(name = "result_id", nullable = false, length = 128)
    private String resultId;

    @Column(nullable = false, length = 32)
    private String state = "PRODUCED";

    @Column(name = "expected_consumers", nullable = false)
    private int expectedConsumers = 1;

    @Column(name = "consumer_count", nullable = false)
    private int consumerCount;

    @Column(name = "consumers_json", columnDefinition = "TEXT")
    private String consumersJson;

    @Column(name = "produced_at", nullable = false)
    private Instant producedAt;

    @Column(name = "first_consumed_at")
    private Instant firstConsumedAt;

    @Column(name = "discarded_at")
    private Instant discardedAt;

    @Column(name = "discard_reason", length = 256)
    private String discardReason;

    public ComputationResultEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getComputationId() { return computationId; }
    public void setComputationId(String computationId) { this.computationId = computationId; }
    public String getResultId() { return resultId; }
    public void setResultId(String resultId) { this.resultId = resultId; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public int getExpectedConsumers() { return expectedConsumers; }
    public void setExpectedConsumers(int expectedConsumers) { this.expectedConsumers = expectedConsumers; }
    public int getConsumerCount() { return consumerCount; }
    public void setConsumerCount(int consumerCount) { this.consumerCount = consumerCount; }
    public String getConsumersJson() { return consumersJson; }
    public void setConsumersJson(String consumersJson) { this.consumersJson = consumersJson; }
    public Instant getProducedAt() { return producedAt; }
    public void setProducedAt(Instant producedAt) { this.producedAt = producedAt; }
    public Instant getFirstConsumedAt() { return firstConsumedAt; }
    public void setFirstConsumedAt(Instant firstConsumedAt) { this.firstConsumedAt = firstConsumedAt; }
    public Instant getDiscardedAt() { return discardedAt; }
    public void setDiscardedAt(Instant discardedAt) { this.discardedAt = discardedAt; }
    public String getDiscardReason() { return discardReason; }
    public void setDiscardReason(String discardReason) { this.discardReason = discardReason; }
}
