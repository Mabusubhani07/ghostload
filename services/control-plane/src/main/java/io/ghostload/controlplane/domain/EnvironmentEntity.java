package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "environments")
public class EnvironmentEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "project_id", nullable = false, length = 36)
    private String projectId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 80)
    private String slug;

    @Column(name = "env_type", nullable = false, length = 32)
    private String envType = "DEVELOPMENT";

    @Column(name = "is_workload_lab", nullable = false)
    private boolean workloadLab;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public EnvironmentEntity() {}

    public EnvironmentEntity(String id, String organizationId, String projectId, String name, String slug, String envType, boolean workloadLab, Instant createdAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.projectId = projectId;
        this.name = name;
        this.slug = slug;
        this.envType = envType;
        this.workloadLab = workloadLab;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getOrganizationId() { return organizationId; }
    public String getProjectId() { return projectId; }
    public String getName() { return name; }
    public String getSlug() { return slug; }
    public String getEnvType() { return envType; }
    public boolean isWorkloadLab() { return workloadLab; }
    public Instant getCreatedAt() { return createdAt; }
}
