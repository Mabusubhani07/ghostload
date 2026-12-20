package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.GeneratedReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GeneratedReportRepository extends JpaRepository<GeneratedReportEntity, String> {
    List<GeneratedReportEntity> findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(String organizationId, String environmentId);
}
