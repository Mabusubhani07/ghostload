package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.AlertRuleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertRuleRepository extends JpaRepository<AlertRuleEntity, String> {
    List<AlertRuleEntity> findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(String organizationId, String environmentId);
}
