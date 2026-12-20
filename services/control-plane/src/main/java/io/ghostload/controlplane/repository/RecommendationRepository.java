package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.RecommendationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecommendationRepository extends JpaRepository<RecommendationEntity, String> {
    Optional<RecommendationEntity> findByFindingId(String findingId);
    List<RecommendationEntity> findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(String organizationId, String environmentId);
}
