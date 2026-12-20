package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.CacheEntryEntity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.PricingModelEntity;
import io.ghostload.controlplane.domain.QueryExecutionEntity;
import io.ghostload.controlplane.domain.ResourceMeasurementEntity;
import io.ghostload.controlplane.repository.CacheEntryRepository;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.PricingModelRepository;
import io.ghostload.controlplane.repository.QueryExecutionRepository;
import io.ghostload.controlplane.repository.ResourceMeasurementRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Cost Intelligence Engine (Phase 5).
 * Explicitly separates measured resource consumption, estimated expenditure,
 * and reclaimability-adjusted potential savings in configured currencies (USD, INR, EUR, etc.).
 */
@Service
public class CostIntelligenceEngine {

    private final TenantAccessService tenantAccessService;
    private final PricingModelRepository pricingRepository;
    private final ComputationRepository computationRepository;
    private final FindingRepository findingRepository;
    private final QueryExecutionRepository queryRepository;
    private final CacheEntryRepository cacheRepository;
    private final ResourceMeasurementRepository measurementRepository;
    private final AuditService auditService;

    public CostIntelligenceEngine(TenantAccessService tenantAccessService,
                                  PricingModelRepository pricingRepository,
                                  ComputationRepository computationRepository,
                                  FindingRepository findingRepository,
                                  QueryExecutionRepository queryRepository,
                                  CacheEntryRepository cacheRepository,
                                  ResourceMeasurementRepository measurementRepository,
                                  AuditService auditService) {
        this.tenantAccessService = tenantAccessService;
        this.pricingRepository = pricingRepository;
        this.computationRepository = computationRepository;
        this.findingRepository = findingRepository;
        this.queryRepository = queryRepository;
        this.cacheRepository = cacheRepository;
        this.measurementRepository = measurementRepository;
        this.auditService = auditService;
    }

    public PricingModelEntity getOrDefaultPricing(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return pricingRepository.findByEnvironmentIdAndOrganizationId(env.getId(), env.getOrganizationId())
                .orElseGet(() -> defaultPricing(env.getOrganizationId(), env.getId()));
    }

    @Transactional
    public PricingModelEntity upsertPricing(AuthenticatedUser user, String environmentId,
                                            String currency, double cpuPerCoreHour, double memoryPerGibHour,
                                            double storagePerGibMonth, double networkEgressPerGib,
                                            double dbQueryPerHour, double reclaimabilityFactor, String notes) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        PricingModelEntity model = pricingRepository
                .findByEnvironmentIdAndOrganizationId(env.getId(), env.getOrganizationId())
                .orElseGet(() -> {
                    PricingModelEntity p = new PricingModelEntity();
                    p.setId(UUID.randomUUID().toString());
                    p.setOrganizationId(env.getOrganizationId());
                    p.setEnvironmentId(env.getId());
                    return p;
                });

        model.setCurrency(currency != null && !currency.isBlank() ? currency.trim().toUpperCase(Locale.ROOT) : "USD");
        model.setCpuPerCoreHour(Math.max(0.0, cpuPerCoreHour));
        model.setMemoryPerGibHour(Math.max(0.0, memoryPerGibHour));
        model.setStoragePerGibMonth(Math.max(0.0, storagePerGibMonth));
        model.setNetworkEgressPerGib(Math.max(0.0, networkEgressPerGib));
        model.setDbQueryPerHour(Math.max(0.0, dbQueryPerHour));
        model.setReclaimabilityFactor(Math.max(0.0, Math.min(1.0, reclaimabilityFactor)));
        model.setNotes(notes);
        model.setUpdatedAt(Instant.now());
        pricingRepository.save(model);

        auditService.record(env.getOrganizationId(), user.userId(), user.email(), "PRICING_MODEL_UPDATED",
                "PRICING_MODEL", model.getId(), Map.of("currency", model.getCurrency(), "reclaimability", model.getReclaimabilityFactor()));
        return model;
    }

    public Map<String, Object> calculateCostSummary(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        String orgId = env.getOrganizationId();
        PricingModelEntity pricing = pricingRepository
                .findByEnvironmentIdAndOrganizationId(env.getId(), orgId)
                .orElseGet(() -> defaultPricing(orgId, env.getId()));

        List<ComputationEntity> comps = computationRepository
                .findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<FindingEntity> findings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<QueryExecutionEntity> queries = queryRepository
                .findByOrganizationIdAndEnvironmentIdOrderByExecutedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<CacheEntryEntity> caches = cacheRepository
                .findByOrganizationIdAndEnvironmentIdOrderByInsertedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<ResourceMeasurementEntity> hostSamples = measurementRepository
                .findByOrganizationIdAndEnvironmentIdOrderByRecordedAtDesc(orgId, environmentId, PageRequest.of(0, 200));

        // 1. Measured resource quantities
        double measuredOpCpuHours = comps.stream()
                .mapToLong(c -> c.getMeasuredCpuMs() != null ? c.getMeasuredCpuMs() : 0L)
                .sum() / 3_600_000.0;
        double measuredAgentCpuHours = hostSamples.stream()
                .mapToDouble(ResourceMeasurementEntity::getCpuCoreSeconds)
                .sum() / 3_600.0;
        double totalMeasuredCpuHours = Math.max(measuredOpCpuHours, measuredAgentCpuHours);

        double totalMemoryGibHours = hostSamples.stream()
                .mapToLong(ResourceMeasurementEntity::getMemoryByteSeconds)
                .sum() / (1024.0 * 1024.0 * 1024.0 * 3600.0);
        double totalNetworkEgressGib = hostSamples.stream()
                .mapToLong(ResourceMeasurementEntity::getNetworkEgressBytes)
                .sum() / (1024.0 * 1024.0 * 1024.0);
        double totalDbQueryHours = queries.stream()
                .mapToLong(QueryExecutionEntity::getExecutionTimeMs)
                .sum() / 3_600_000.0;

        // 2. Attributed avoidable quantities from active non-dismissed findings
        double avoidableCpuHours = 0.0;
        Map<String, Double> avoidableCostByService = new LinkedHashMap<>();
        Map<String, Double> avoidableCostByCategory = new LinkedHashMap<>();

        for (FindingEntity f : findings) {
            if (f.getStatus() == FindingStatus.FALSE_POSITIVE || f.getStatus() == FindingStatus.DISMISSED) continue;
            long cpuMs = f.getAvoidableCpuMs() != null ? f.getAvoidableCpuMs() : 0L;
            double fCpuHrs = (cpuMs * Math.max(1L, f.getOccurrenceCount())) / 3_600_000.0;
            avoidableCpuHours += fCpuHrs;
            double fCost = fCpuHrs * pricing.getCpuPerCoreHour();
            avoidableCostByService.merge(f.getServiceName(), fCost, Double::sum);
            avoidableCostByCategory.merge(f.getCategory(), fCost, Double::sum);
        }

        double discardedDbHours = queries.stream().filter(QueryExecutionEntity::isResultDiscarded)
                .mapToLong(QueryExecutionEntity::getExecutionTimeMs).sum() / 3_600_000.0;
        double unusedCacheGibHours = caches.stream().filter(CacheEntryEntity::isExpiredUnused)
                .mapToDouble(c -> (c.getSizeBytes() / (1024.0 * 1024.0 * 1024.0)) * (c.getTtlMs() / 3_600_000.0))
                .sum();

        // 3. Estimated expenditures & reclaimability-adjusted potential savings
        double estimatedObservedInfraCost =
                (totalMeasuredCpuHours * pricing.getCpuPerCoreHour())
                + (totalMemoryGibHours * pricing.getMemoryPerGibHour())
                + (totalNetworkEgressGib * pricing.getNetworkEgressPerGib())
                + (totalDbQueryHours * pricing.getDbQueryPerHour());

        double estimatedAvoidableCost =
                (avoidableCpuHours * pricing.getCpuPerCoreHour())
                + (discardedDbHours * pricing.getDbQueryPerHour())
                + (unusedCacheGibHours * pricing.getMemoryPerGibHour());

        double potentialReclaimableSavings = estimatedAvoidableCost * pricing.getReclaimabilityFactor();

        // Extrapolate hourly/daily/monthly estimates transparently based on observed window duration
        double observedWindowHours = computeObservedWindowHours(comps, hostSamples);
        double hourlyRateFactor = observedWindowHours > 0 ? (1.0 / observedWindowHours) : 0.0;

        List<Map<String, Object>> byService = new ArrayList<>();
        for (Map.Entry<String, Double> e : avoidableCostByService.entrySet()) {
            byService.add(Map.of(
                    "serviceName", e.getKey(),
                    "estimatedAvoidableCost", round6(e.getValue()),
                    "potentialReclaimableSavings", round6(e.getValue() * pricing.getReclaimabilityFactor())
            ));
        }

        List<Map<String, Object>> byCategory = new ArrayList<>();
        for (Map.Entry<String, Double> e : avoidableCostByCategory.entrySet()) {
            byCategory.add(Map.of(
                    "category", e.getKey(),
                    "estimatedAvoidableCost", round6(e.getValue()),
                    "potentialReclaimableSavings", round6(e.getValue() * pricing.getReclaimabilityFactor())
            ));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environmentId", env.getId());
        out.put("currency", pricing.getCurrency());
        out.put("pricingModel", pricing);
        out.put("measuredExpenditureStatus", "NOT_CONNECTED_TO_CLOUD_BILLING");
        out.put("measuredQuantities", Map.of(
                "totalCpuCoreHours", round6(totalMeasuredCpuHours),
                "avoidableCpuCoreHours", round6(avoidableCpuHours),
                "memoryGibHours", round6(totalMemoryGibHours),
                "discardedDbQueryHours", round6(discardedDbHours),
                "unusedCacheGibHours", round6(unusedCacheGibHours),
                "observedWindowHours", round6(observedWindowHours)
        ));
        out.put("estimatedObservedInfraCost", round6(estimatedObservedInfraCost));
        out.put("estimatedAvoidableCost", round6(estimatedAvoidableCost));
        out.put("potentialReclaimableSavings", round6(potentialReclaimableSavings));
        out.put("projectedMonthlyAvoidableEstimate", round6(estimatedAvoidableCost * hourlyRateFactor * 24.0 * 30.0));
        out.put("projectedMonthlyReclaimableEstimate", round6(potentialReclaimableSavings * hourlyRateFactor * 24.0 * 30.0));
        out.put("wasteCostRatio", estimatedObservedInfraCost > 0
                ? round6(Math.min(1.0, estimatedAvoidableCost / estimatedObservedInfraCost)) : null);
        out.put("assumptions", List.of(
                "Estimated figures multiply directly measured CPU/DB/cache telemetry by configured unit prices.",
                "Potential savings apply the configured reclaimability factor (" + (int) (pricing.getReclaimabilityFactor() * 100)
                        + "%) because reducing CPU consumption only lowers cloud bills when autoscaling, rightsizing, or node consolidation reclaims capacity.",
                "Actual cloud billing invoice reconciliation is separate from estimated expenditure."
        ));
        out.put("byService", byService);
        out.put("byCategory", byCategory);
        out.put("calculatedAt", Instant.now().toString());
        return out;
    }

    private PricingModelEntity defaultPricing(String orgId, String envId) {
        PricingModelEntity p = new PricingModelEntity();
        p.setId("default-" + envId);
        p.setOrganizationId(orgId);
        p.setEnvironmentId(envId);
        p.setCurrency("USD");
        p.setCpuPerCoreHour(0.048);
        p.setMemoryPerGibHour(0.006);
        p.setStoragePerGibMonth(0.10);
        p.setNetworkEgressPerGib(0.09);
        p.setDbQueryPerHour(0.12);
        p.setReclaimabilityFactor(0.65);
        p.setNotes("Default baseline on-demand compute estimate (editable per environment).");
        p.setUpdatedAt(Instant.now());
        return p;
    }

    private double computeObservedWindowHours(List<ComputationEntity> comps, List<ResourceMeasurementEntity> samples) {
        Instant min = null;
        Instant max = null;
        for (ComputationEntity c : comps) {
            Instant ts = c.getStartedAt() != null ? c.getStartedAt() : c.getCreatedAt();
            if (min == null || ts.isBefore(min)) min = ts;
            if (max == null || ts.isAfter(max)) max = ts;
        }
        for (ResourceMeasurementEntity s : samples) {
            if (min == null || s.getRecordedAt().isBefore(min)) min = s.getRecordedAt();
            if (max == null || s.getRecordedAt().isAfter(max)) max = s.getRecordedAt();
        }
        if (min == null || max == null) return 0.0;
        long ms = Math.max(60_000L, java.time.Duration.between(min, max).toMillis());
        return ms / 3_600_000.0;
    }

    private double round6(double v) {
        return Math.round(v * 1_000_000.0) / 1_000_000.0;
    }
}
