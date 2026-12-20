package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.ResourceMeasurementEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResourceMeasurementRepository extends JpaRepository<ResourceMeasurementEntity, String> {
    List<ResourceMeasurementEntity> findByOrganizationIdAndEnvironmentIdOrderByRecordedAtDesc(
            String organizationId, String environmentId, Pageable pageable);
}
