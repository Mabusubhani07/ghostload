package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.ServiceDependencyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceDependencyRepository extends JpaRepository<ServiceDependencyEntity, String> {
    Optional<ServiceDependencyEntity> findByEnvironmentIdAndSourceServiceAndTargetNameAndTargetType(
            String environmentId, String sourceService, String targetName, String targetType);
    List<ServiceDependencyEntity> findByOrganizationIdAndEnvironmentId(String organizationId, String environmentId);
}
