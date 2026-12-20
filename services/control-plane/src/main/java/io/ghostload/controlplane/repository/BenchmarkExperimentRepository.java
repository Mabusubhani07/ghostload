package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.BenchmarkExperimentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BenchmarkExperimentRepository extends JpaRepository<BenchmarkExperimentEntity, String> {
    List<BenchmarkExperimentEntity> findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(String organizationId, String environmentId);
}
