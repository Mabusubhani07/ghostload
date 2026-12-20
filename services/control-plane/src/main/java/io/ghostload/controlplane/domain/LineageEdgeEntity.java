package io.ghostload.controlplane.domain;

import io.ghostload.contracts.v1.LineageEdgeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "lineage_edges")
public class LineageEdgeEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "computation_id", nullable = false, length = 36)
    private String computationId;

    @Column(name = "source_node_key", nullable = false, length = 160)
    private String sourceNodeKey;

    @Column(name = "target_node_key", nullable = false, length = 160)
    private String targetNodeKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "edge_type", nullable = false, length = 48)
    private LineageEdgeType edgeType;

    @Column(length = 160)
    private String label;

    @Column(name = "event_timestamp")
    private Instant eventTimestamp;

    public LineageEdgeEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getComputationId() { return computationId; }
    public void setComputationId(String computationId) { this.computationId = computationId; }
    public String getSourceNodeKey() { return sourceNodeKey; }
    public void setSourceNodeKey(String sourceNodeKey) { this.sourceNodeKey = sourceNodeKey; }
    public String getTargetNodeKey() { return targetNodeKey; }
    public void setTargetNodeKey(String targetNodeKey) { this.targetNodeKey = targetNodeKey; }
    public LineageEdgeType getEdgeType() { return edgeType; }
    public void setEdgeType(LineageEdgeType edgeType) { this.edgeType = edgeType; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public Instant getEventTimestamp() { return eventTimestamp; }
    public void setEventTimestamp(Instant eventTimestamp) { this.eventTimestamp = eventTimestamp; }
}
