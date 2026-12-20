package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.contracts.v1.FindingStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FindingRepository extends JpaRepository<FindingEntity, String> {
    Optional<FindingEntity> findByEnvironmentIdAndFingerprint(String environmentId, String fingerprint);
    Optional<FindingEntity> findByIdAndOrganizationId(String id, String organizationId);
    List<FindingEntity> findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(String organizationId, String environmentId, Pageable pageable);
    List<FindingEntity> findByComputationIdAndOrganizationId(String computationId, String organizationId);
    long countByOrganizationIdAndEnvironmentIdAndStatus(String organizationId, String environmentId, FindingStatus status);
    long countByOrganizationIdAndEnvironmentId(String organizationId, String environmentId);
}
