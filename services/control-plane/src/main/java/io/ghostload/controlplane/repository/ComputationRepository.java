package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.ComputationEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ComputationRepository extends JpaRepository<ComputationEntity, String> {
    Optional<ComputationEntity> findByEnvironmentIdAndOperationId(String environmentId, String operationId);
    Optional<ComputationEntity> findFirstByEnvironmentIdAndTraceIdOrderByCreatedAtAsc(String environmentId, String traceId);
    Optional<ComputationEntity> findByIdAndOrganizationId(String id, String organizationId);
    List<ComputationEntity> findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(String organizationId, String environmentId, Pageable pageable);
    long countByOrganizationIdAndEnvironmentId(String organizationId, String environmentId);
}
