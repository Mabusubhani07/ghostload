package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.CacheEntryEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CacheEntryRepository extends JpaRepository<CacheEntryEntity, String> {
    Optional<CacheEntryEntity> findByEnvironmentIdAndServiceNameAndCacheKey(String environmentId, String serviceName, String cacheKey);
    List<CacheEntryEntity> findByOrganizationIdAndEnvironmentIdOrderByInsertedAtDesc(String organizationId, String environmentId, Pageable pageable);
    List<CacheEntryEntity> findByComputationIdAndOrganizationId(String computationId, String organizationId);
}
