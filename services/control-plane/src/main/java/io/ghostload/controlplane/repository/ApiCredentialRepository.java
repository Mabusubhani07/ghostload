package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.ApiCredentialEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApiCredentialRepository extends JpaRepository<ApiCredentialEntity, String> {
    Optional<ApiCredentialEntity> findByKeyHashAndRevokedFalse(String keyHash);
    List<ApiCredentialEntity> findByEnvironmentIdAndOrganizationIdOrderByCreatedAtDesc(String environmentId, String organizationId);
    Optional<ApiCredentialEntity> findByIdAndOrganizationId(String id, String organizationId);
}
