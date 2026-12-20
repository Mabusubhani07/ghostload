package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.QueryExecutionEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QueryExecutionRepository extends JpaRepository<QueryExecutionEntity, String> {
    List<QueryExecutionEntity> findByComputationIdAndOrganizationIdOrderByExecutedAtAsc(String computationId, String organizationId);
    List<QueryExecutionEntity> findByOrganizationIdAndEnvironmentIdOrderByExecutedAtDesc(String organizationId, String environmentId, Pageable pageable);
}
