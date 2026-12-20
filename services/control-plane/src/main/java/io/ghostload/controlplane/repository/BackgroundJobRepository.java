package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.BackgroundJobEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BackgroundJobRepository extends JpaRepository<BackgroundJobEntity, String> {
    Optional<BackgroundJobEntity> findByEnvironmentIdAndJobId(String environmentId, String jobId);
    List<BackgroundJobEntity> findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(String organizationId, String environmentId, Pageable pageable);
    List<BackgroundJobEntity> findByOriginComputationIdOrExecutionComputationId(String originComputationId, String executionComputationId);
}
