package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.FindingCommentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FindingCommentRepository extends JpaRepository<FindingCommentEntity, String> {
    List<FindingCommentEntity> findByFindingIdAndOrganizationIdOrderByCreatedAtAsc(String findingId, String organizationId);
}
