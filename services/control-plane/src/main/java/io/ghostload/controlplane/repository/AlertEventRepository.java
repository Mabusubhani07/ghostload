package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.AlertEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertEventRepository extends JpaRepository<AlertEventEntity, String> {
    List<AlertEventEntity> findByOrganizationIdAndEnvironmentIdOrderByTriggeredAtDesc(String organizationId, String environmentId);
}
