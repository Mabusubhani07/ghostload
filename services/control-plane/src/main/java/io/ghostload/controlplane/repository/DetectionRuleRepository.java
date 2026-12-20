package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.DetectionRuleEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DetectionRuleRepository extends JpaRepository<DetectionRuleEntity, String> {
}
