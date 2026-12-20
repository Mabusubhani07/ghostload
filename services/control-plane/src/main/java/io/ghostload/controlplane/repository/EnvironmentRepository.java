package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.EnvironmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EnvironmentRepository extends JpaRepository<EnvironmentEntity, String> {
    List<EnvironmentEntity> findByProjectIdOrderByCreatedAtAsc(String projectId);
    List<EnvironmentEntity> findByOrganizationIdOrderByCreatedAtAsc(String organizationId);
    Optional<EnvironmentEntity> findByIdAndOrganizationId(String id, String organizationId);
    boolean existsByProjectIdAndSlug(String projectId, String slug);
}
