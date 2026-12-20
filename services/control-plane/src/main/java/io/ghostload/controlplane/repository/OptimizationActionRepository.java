package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.OptimizationActionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OptimizationActionRepository extends JpaRepository<OptimizationActionEntity, String> {
    List<OptimizationActionEntity> findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(String organizationId, String environmentId);
    Optional<OptimizationActionEntity> findByIdAndOrganizationId(String id, String organizationId);
}
