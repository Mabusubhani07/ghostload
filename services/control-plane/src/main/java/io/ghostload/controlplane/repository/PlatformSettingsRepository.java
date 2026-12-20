package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.PlatformSettingsEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PlatformSettingsRepository extends JpaRepository<PlatformSettingsEntity, String> {
    Optional<PlatformSettingsEntity> findByOrganizationId(String organizationId);
}
