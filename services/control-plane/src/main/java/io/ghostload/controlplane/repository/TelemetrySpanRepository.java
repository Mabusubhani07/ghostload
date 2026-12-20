package io.ghostload.controlplane.repository;

import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TelemetrySpanRepository extends JpaRepository<TelemetrySpanEntity, String> {
    boolean existsByEnvironmentIdAndTraceIdAndSpanId(String environmentId, String traceId, String spanId);
    List<TelemetrySpanEntity> findByComputationIdAndOrganizationIdOrderByStartTimeAsc(String computationId, String organizationId);
    List<TelemetrySpanEntity> findByEnvironmentIdAndTraceIdOrderByStartTimeAsc(String environmentId, String traceId);
}
