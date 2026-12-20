package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.LineageNodeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LineageNodeRepository extends JpaRepository<LineageNodeEntity, String> {
    Optional<LineageNodeEntity> findByComputationIdAndNodeKey(String computationId, String nodeKey);
    List<LineageNodeEntity> findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(String computationId, String organizationId);
}
