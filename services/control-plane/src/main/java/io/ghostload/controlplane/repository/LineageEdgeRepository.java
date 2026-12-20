package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.LineageEdgeEntity;
import io.ghostload.contracts.v1.LineageEdgeType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LineageEdgeRepository extends JpaRepository<LineageEdgeEntity, String> {
    boolean existsByComputationIdAndSourceNodeKeyAndTargetNodeKeyAndEdgeType(
            String computationId, String sourceNodeKey, String targetNodeKey, LineageEdgeType edgeType);
    List<LineageEdgeEntity> findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(String computationId, String organizationId);
}
