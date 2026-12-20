package io.ghostload.controlplane.domain;

import io.ghostload.contracts.v1.LineageNodeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "lineage_nodes")
public class LineageNodeEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "environment_id", nullable = false, length = 36)
    private String environmentId;

    @Column(name = "computation_id", nullable = false, length = 36)
    private String computationId;

    @Column(name = "node_key", nullable = false, length = 160)
    private String nodeKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "node_type", nullable = false, length = 48)
    private LineageNodeType nodeType;

    @Column(nullable = false, length = 256)
    private String label;

    @Column(name = "service_name", length = 160)
    private String serviceName;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "metadata_json", columnDefinition = "TEXT")
    private String metadataJson;

    @Column(name = "event_timestamp")
    private Instant eventTimestamp;

    public LineageNodeEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getComputationId() { return computationId; }
    public void setComputationId(String computationId) { this.computationId = computationId; }
    public String getNodeKey() { return nodeKey; }
    public void setNodeKey(String nodeKey) { this.nodeKey = nodeKey; }
    public LineageNodeType getNodeType() { return nodeType; }
    public void setNodeType(LineageNodeType nodeType) { this.nodeType = nodeType; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMetadataJson() { return metadataJson; }
    public void setMetadataJson(String metadataJson) { this.metadataJson = metadataJson; }
    public Instant getEventTimestamp() { return eventTimestamp; }
    public void setEventTimestamp(Instant eventTimestamp) { this.eventTimestamp = eventTimestamp; }
}
