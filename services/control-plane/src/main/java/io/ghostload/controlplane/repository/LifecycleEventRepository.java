package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.LifecycleEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LifecycleEventRepository extends JpaRepository<LifecycleEventEntity, String> {
    boolean existsByOrganizationIdAndEventId(String organizationId, String eventId);
    List<LifecycleEventEntity> findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(String computationId, String organizationId);
}
