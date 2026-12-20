package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.MonitoredServiceEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.MonitoredServiceRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OverviewService {

    private final TenantAccessService tenantAccessService;
    private final MonitoredServiceRepository serviceRepository;
    private final ComputationRepository computationRepository;
    private final FindingRepository findingRepository;

    public OverviewService(TenantAccessService tenantAccessService,
                           MonitoredServiceRepository serviceRepository,
                           ComputationRepository computationRepository,
                           FindingRepository findingRepository) {
        this.tenantAccessService = tenantAccessService;
        this.serviceRepository = serviceRepository;
        this.computationRepository = computationRepository;
        this.findingRepository = findingRepository;
    }

    public Map<String, Object> getEnvironmentOverview(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        String orgId = env.getOrganizationId();

        List<MonitoredServiceEntity> services = serviceRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastSeenAtDesc(orgId, environmentId);
        long totalOperations = computationRepository.countByOrganizationIdAndEnvironmentId(orgId, environmentId);
        List<ComputationEntity> recentComputations = computationRepository
                .findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<FindingEntity> findings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(orgId, environmentId, PageRequest.of(0, 100));

        long openFindings = findings.stream().filter(f -> f.getStatus() == FindingStatus.OPEN || f.getStatus() == FindingStatus.ACKNOWLEDGED).count();
        long confirmedFindings = findings.stream().filter(f -> f.getConfidence() == FindingConfidence.CONFIRMED).count();

        long totalMeasuredCpuMs = recentComputations.stream()
                .mapToLong(c -> c.getMeasuredCpuMs() != null ? c.getMeasuredCpuMs() : 0L)
                .sum();
        long confirmedAvoidableCpuMs = findings.stream()
                .filter(f -> f.getConfidence() == FindingConfidence.CONFIRMED && f.getStatus() != FindingStatus.FALSE_POSITIVE && f.getStatus() != FindingStatus.DISMISSED)
                .mapToLong(f -> f.getAvoidableCpuMs() != null ? f.getAvoidableCpuMs() : 0L)
                .sum();
        long totalPostCancelDurationMs = findings.stream()
                .filter(f -> f.getStatus() != FindingStatus.FALSE_POSITIVE && f.getStatus() != FindingStatus.DISMISSED)
                .mapToLong(f -> f.getPostCancelDurationMs() != null ? f.getPostCancelDurationMs() : 0L)
                .sum();

        Double wasteRatio = (totalMeasuredCpuMs > 0)
                ? Math.min(1.0, (double) confirmedAvoidableCpuMs / (double) totalMeasuredCpuMs)
                : null;

        long completeTelemetryCount = recentComputations.stream()
                .filter(c -> "COMPLETE".equals(c.getTelemetryCompleteness()))
                .count();
        Double telemetryCoverage = recentComputations.isEmpty()
                ? null
                : (double) completeTelemetryCount / (double) recentComputations.size();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("environmentId", env.getId());
        response.put("environmentName", env.getName());
        response.put("isWorkloadLab", env.isWorkloadLab());
        response.put("connected", !services.isEmpty() || totalOperations > 0);
        response.put("activeServices", services.size());
        response.put("totalMonitoredOperations", totalOperations);
        response.put("openFindings", openFindings);
        response.put("confirmedFindings", confirmedFindings);
        response.put("confirmedAvoidableCpuMs", confirmedAvoidableCpuMs);
        response.put("totalMeasuredCpuMs", totalMeasuredCpuMs);
        response.put("totalPostCancelDurationMs", totalPostCancelDurationMs);
        response.put("wasteRatio", wasteRatio);
        response.put("telemetryCoverage", telemetryCoverage);
        response.put("estimatedExpenditureStatus", "unavailable");
        response.put("estimatedExpenditureNote", "Pricing models are configured in Phase 5 (Cost Intelligence).");
        response.put("measurementScope", "Environment " + env.getName() + " (recent window up to 200 operations)");
        response.put("measuredAt", Instant.now().toString());
        response.put("services", services);
        response.put("recentFindings", findings.stream().limit(10).toList());
        return response;
    }
}
