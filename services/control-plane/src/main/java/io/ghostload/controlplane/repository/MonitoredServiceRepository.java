package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.MonitoredServiceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MonitoredServiceRepository extends JpaRepository<MonitoredServiceEntity, String> {
    Optional<MonitoredServiceEntity> findByEnvironmentIdAndServiceName(String environmentId, String serviceName);
    List<MonitoredServiceEntity> findByOrganizationIdAndEnvironmentIdOrderByLastSeenAtDesc(String organizationId, String environmentId);
    long countByOrganizationIdAndEnvironmentId(String organizationId, String environmentId);
}
