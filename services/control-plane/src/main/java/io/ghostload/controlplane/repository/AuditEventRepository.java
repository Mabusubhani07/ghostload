package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.AuditEventEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, String> {
    List<AuditEventEntity> findByOrganizationIdOrderByCreatedAtDesc(String organizationId, Pageable pageable);
}
