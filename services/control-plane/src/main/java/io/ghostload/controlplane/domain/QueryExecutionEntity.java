package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "query_executions")
public class QueryExecutionEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "computation_id", nullable = false, length = 36)
    private String computationId;

    @Column(name = "service_name", nullable = false, length = 160)
    private String serviceName;

    @Column(name = "query_fingerprint", nullable = false, length = 256)
    private String queryFingerprint;

    @Column(name = "execution_time_ms", nullable = false)
    private long executionTimeMs;

    @Column(name = "rows_returned", nullable = false)
    private int rowsReturned;

    @Column(name = "rows_used", nullable = false)
    private int rowsUsed;

    @Column(name = "write_operation", nullable = false)
    private boolean writeOperation;

    @Column(name = "result_discarded", nullable = false)
    private boolean resultDiscarded;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt;

    public QueryExecutionEntity() {}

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
    public String getQueryFingerprint() { return queryFingerprint; }
    public void setQueryFingerprint(String queryFingerprint) { this.queryFingerprint = queryFingerprint; }
    public long getExecutionTimeMs() { return executionTimeMs; }
    public void setExecutionTimeMs(long executionTimeMs) { this.executionTimeMs = executionTimeMs; }
    public int getRowsReturned() { return rowsReturned; }
    public void setRowsReturned(int rowsReturned) { this.rowsReturned = rowsReturned; }
    public int getRowsUsed() { return rowsUsed; }
    public void setRowsUsed(int rowsUsed) { this.rowsUsed = rowsUsed; }
    public boolean isWriteOperation() { return writeOperation; }
    public void setWriteOperation(boolean writeOperation) { this.writeOperation = writeOperation; }
    public boolean isResultDiscarded() { return resultDiscarded; }
    public void setResultDiscarded(boolean resultDiscarded) { this.resultDiscarded = resultDiscarded; }
    public Instant getExecutedAt() { return executedAt; }
    public void setExecutedAt(Instant executedAt) { this.executedAt = executedAt; }
}
