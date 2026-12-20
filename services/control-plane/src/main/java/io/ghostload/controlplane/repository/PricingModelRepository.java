package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.PricingModelEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PricingModelRepository extends JpaRepository<PricingModelEntity, String> {
    Optional<PricingModelEntity> findByEnvironmentIdAndOrganizationId(String environmentId, String organizationId);
}
