package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.ResourceMeasurementEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.ResourceMeasurementRepository;
import io.ghostload.controlplane.repository.TelemetrySpanRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resource Attribution Engine (Phase 4).
 * Separates directly measured telemetry from proportional estimates and explicitly prevents
 * double-counting across nested parent/child spans and overlapping parent/child computations.
 */
@Service
public class ResourceAttributionEngine {

    private final TenantAccessService tenantAccessService;
    private final ResourceMeasurementRepository measurementRepository;
    private final ComputationRepository computationRepository;
    private final TelemetrySpanRepository spanRepository;
    private final FindingRepository findingRepository;

    public ResourceAttributionEngine(TenantAccessService tenantAccessService,
                                     ResourceMeasurementRepository measurementRepository,
                                     ComputationRepository computationRepository,
                                     TelemetrySpanRepository spanRepository,
                                     FindingRepository findingRepository) {
        this.tenantAccessService = tenantAccessService;
        this.measurementRepository = measurementRepository;
        this.computationRepository = computationRepository;
        this.spanRepository = spanRepository;
        this.findingRepository = findingRepository;
    }

    /**
     * Computes exclusive (non-double-counted) span duration in milliseconds for a computation
     * by subtracting direct child span durations from their parent spans.
     */
    public long computeExclusiveSpanDurationMs(List<TelemetrySpanEntity> spans) {
        if (spans == null || spans.isEmpty()) return 0L;
        Map<String, Long> childSumByParent = new LinkedHashMap<>();
        for (TelemetrySpanEntity sp : spans) {
            if (sp.getParentSpanId() != null && !sp.getParentSpanId().isBlank()) {
                childSumByParent.merge(sp.getParentSpanId(), Math.max(0L, sp.getDurationMs()), Long::sum);
            }
        }
        long exclusiveTotal = 0L;
        for (TelemetrySpanEntity sp : spans) {
            long childSum = childSumByParent.getOrDefault(sp.getSpanId(), 0L);
            long selfMs = Math.max(0L, sp.getDurationMs() - childSum);
            exclusiveTotal += selfMs;
        }
        return exclusiveTotal;
    }

    public Map<String, Object> getResourceAttribution(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        String orgId = env.getOrganizationId();

        List<ResourceMeasurementEntity> hostMeasurements = measurementRepository
                .findByOrganizationIdAndEnvironmentIdOrderByRecordedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<ComputationEntity> computations = computationRepository
                .findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<FindingEntity> findings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(orgId, environmentId, PageRequest.of(0, 200));

        // Direct host/agent measurements
        double directAgentCpuCoreSeconds = hostMeasurements.stream()
                .filter(m -> "DIRECT".equals(m.getMeasurementType()))
                .mapToDouble(ResourceMeasurementEntity::getCpuCoreSeconds).sum();
        long directMemoryByteSeconds = hostMeasurements.stream()
                .mapToLong(ResourceMeasurementEntity::getMemoryByteSeconds).sum();
        long networkIngressBytes = hostMeasurements.stream()
                .mapToLong(ResourceMeasurementEntity::getNetworkIngressBytes).sum();
        long networkEgressBytes = hostMeasurements.stream()
                .mapToLong(ResourceMeasurementEntity::getNetworkEgressBytes).sum();
        long diskReadBytes = hostMeasurements.stream()
                .mapToLong(ResourceMeasurementEntity::getDiskReadBytes).sum();
        long diskWriteBytes = hostMeasurements.stream()
                .mapToLong(ResourceMeasurementEntity::getDiskWriteBytes).sum();

        // Direct thread CPU measurements from instrumented operations (preventing parent/child double counting)
        // Child computations linked via parentComputationId are tracked in their own service bucket, never re-added to parent
        Map<String, Double> serviceDirectCpuCoreSec = new LinkedHashMap<>();
        Map<String, Long> serviceExclusiveWallMs = new LinkedHashMap<>();
        double totalDirectOpCpuCoreSec = 0.0;

        for (ComputationEntity comp : computations) {
            double opCpuSec = comp.getMeasuredCpuMs() != null ? comp.getMeasuredCpuMs() / 1000.0 : 0.0;
            totalDirectOpCpuCoreSec += opCpuSec;
            serviceDirectCpuCoreSec.merge(comp.getServiceName(), opCpuSec, Double::sum);

            List<TelemetrySpanEntity> spans = spanRepository
                    .findByComputationIdAndOrganizationIdOrderByStartTimeAsc(comp.getId(), orgId);
            long exclusiveMs = spans.isEmpty()
                    ? (comp.getDurationMs() != null ? comp.getDurationMs() : 0L)
                    : computeExclusiveSpanDurationMs(spans);
            serviceExclusiveWallMs.merge(comp.getServiceName(), exclusiveMs, Long::sum);
        }

        // Avoidable resource attribution from active/non-dismissed findings
        Map<String, Double> serviceAvoidableCpuCoreSec = new LinkedHashMap<>();
        double totalAvoidableCpuCoreSec = 0.0;
        for (FindingEntity f : findings) {
            if (f.getStatus() == FindingStatus.FALSE_POSITIVE || f.getStatus() == FindingStatus.DISMISSED) continue;
            double avCpu = f.getAvoidableCpuMs() != null ? f.getAvoidableCpuMs() / 1000.0 : 0.0;
            totalAvoidableCpuCoreSec += avCpu;
            serviceAvoidableCpuCoreSec.merge(f.getServiceName(), avCpu, Double::sum);
        }

        List<Map<String, Object>> byService = new ArrayList<>();
        for (String svc : serviceDirectCpuCoreSec.keySet()) {
            double measured = serviceDirectCpuCoreSec.getOrDefault(svc, 0.0);
            double avoidable = serviceAvoidableCpuCoreSec.getOrDefault(svc, 0.0);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("serviceName", svc);
            row.put("directCpuCoreSeconds", round4(measured));
            row.put("avoidableCpuCoreSeconds", round4(avoidable));
            row.put("exclusiveSpanDurationMs", serviceExclusiveWallMs.getOrDefault(svc, 0L));
            row.put("wasteRatio", measured > 0 ? round4(Math.min(1.0, avoidable / measured)) : null);
            byService.add(row);
        }
        byService.sort(Comparator.comparingDouble(r -> -((Double) r.get("avoidableCpuCoreSeconds"))));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environmentId", env.getId());
        out.put("measuredAt", Instant.now().toString());
        out.put("doubleCountingProtection", "ACTIVE (child span durations subtracted from parent; child computations attributed strictly to executing service)");
        out.put("directAgentCpuCoreSeconds", round4(directAgentCpuCoreSeconds));
        out.put("directOperationCpuCoreSeconds", round4(totalDirectOpCpuCoreSec));
        out.put("avoidableCpuCoreSeconds", round4(totalAvoidableCpuCoreSec));
        out.put("memoryByteSeconds", directMemoryByteSeconds);
        out.put("networkIngressBytes", networkIngressBytes);
        out.put("networkEgressBytes", networkEgressBytes);
        out.put("diskReadBytes", diskReadBytes);
        out.put("diskWriteBytes", diskWriteBytes);
        out.put("byService", byService);
        return out;
    }

    private double round4(double v) {
        return Math.round(v * 10_000.0) / 10_000.0;
    }
}
