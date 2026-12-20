package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.ComputationEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ComputationRepository extends JpaRepository<ComputationEntity, String> {
    Optional<ComputationEntity> findByEnvironmentIdAndOperationId(String environmentId, String operationId);
    Optional<ComputationEntity> findFirstByEnvironmentIdAndTraceIdOrderByCreatedAtAsc(String environmentId, String traceId);
    Optional<ComputationEntity> findFirstByEnvironmentIdAndMessageIdOrderByCreatedAtAsc(String environmentId, String messageId);
    Optional<ComputationEntity> findByIdAndOrganizationId(String id, String organizationId);
    List<ComputationEntity> findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(String organizationId, String environmentId, Pageable pageable);
    List<ComputationEntity> findByEnvironmentIdAndServiceNameAndEquivalenceKeyAndStartedAtAfterOrderByStartedAtDesc(
            String environmentId, String serviceName, String equivalenceKey, Instant since);
    List<ComputationEntity> findByEnvironmentIdAndIdempotencyKeyOrderByStartedAtAsc(String environmentId, String idempotencyKey);
    List<ComputationEntity> findByParentComputationIdAndOrganizationId(String parentComputationId, String organizationId);
    List<ComputationEntity> findByEnvironmentIdAndMessageIdOrderByCreatedAtAsc(String environmentId, String messageId);
    List<ComputationEntity> findByEnvironmentIdAndServiceNameAndOperationNameAndScheduledTaskTrueOrderByCreatedAtDesc(
            String environmentId, String serviceName, String operationName);
    long countByOrganizationIdAndEnvironmentId(String organizationId, String environmentId);
}
