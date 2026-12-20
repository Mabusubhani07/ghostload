package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.ProjectEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<ProjectEntity, String> {
    List<ProjectEntity> findByOrganizationIdOrderByCreatedAtAsc(String organizationId);
    Optional<ProjectEntity> findByIdAndOrganizationId(String id, String organizationId);
    boolean existsByOrganizationIdAndSlug(String organizationId, String slug);
}
