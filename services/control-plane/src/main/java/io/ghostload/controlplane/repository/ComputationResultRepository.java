package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.ComputationResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ComputationResultRepository extends JpaRepository<ComputationResultEntity, String> {
    Optional<ComputationResultEntity> findByComputationIdAndResultId(String computationId, String resultId);
    List<ComputationResultEntity> findByComputationIdAndOrganizationIdOrderByProducedAtAsc(String computationId, String organizationId);
}
