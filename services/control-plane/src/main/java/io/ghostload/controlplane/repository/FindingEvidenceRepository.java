package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.FindingEvidenceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FindingEvidenceRepository extends JpaRepository<FindingEvidenceEntity, String> {
    List<FindingEvidenceEntity> findByFindingIdAndOrganizationIdOrderByObservedAtAsc(String findingId, String organizationId);
    boolean existsByFindingIdAndEvidenceTypeAndReferenceId(String findingId, String evidenceType, String referenceId);
}
