package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.BackgroundJobEntity;
import io.ghostload.controlplane.domain.CacheEntryEntity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.MonitoredServiceEntity;
import io.ghostload.controlplane.domain.QueryExecutionEntity;
import io.ghostload.controlplane.domain.ServiceDependencyEntity;
import io.ghostload.controlplane.repository.BackgroundJobRepository;
import io.ghostload.controlplane.repository.CacheEntryRepository;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.MonitoredServiceRepository;
import io.ghostload.controlplane.repository.QueryExecutionRepository;
import io.ghostload.controlplane.repository.ServiceDependencyRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Constructs observed infrastructure topology and detailed Service Intelligence profiles
 * strictly from persisted telemetry (zero fabricated nodes or edges).
 */
@Service
public class TopologyService {

    private final TenantAccessService tenantAccessService;
    private final MonitoredServiceRepository serviceRepository;
    private final ComputationRepository computationRepository;
    private final FindingRepository findingRepository;
    private final QueryExecutionRepository queryRepository;
    private final CacheEntryRepository cacheRepository;
    private final BackgroundJobRepository jobRepository;
    private final ServiceDependencyRepository dependencyRepository;

    public TopologyService(TenantAccessService tenantAccessService,
                           MonitoredServiceRepository serviceRepository,
                           ComputationRepository computationRepository,
                           FindingRepository findingRepository,
                           QueryExecutionRepository queryRepository,
                           CacheEntryRepository cacheRepository,
                           BackgroundJobRepository jobRepository,
                           ServiceDependencyRepository dependencyRepository) {
        this.tenantAccessService = tenantAccessService;
        this.serviceRepository = serviceRepository;
        this.computationRepository = computationRepository;
        this.findingRepository = findingRepository;
        this.queryRepository = queryRepository;
        this.cacheRepository = cacheRepository;
        this.jobRepository = jobRepository;
        this.dependencyRepository = dependencyRepository;
    }

    public Map<String, Object> getObservedTopology(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        String orgId = env.getOrganizationId();

        List<MonitoredServiceEntity> services = serviceRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastSeenAtDesc(orgId, environmentId);
        List<FindingEntity> findings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<QueryExecutionEntity> queries = queryRepository
                .findByOrganizationIdAndEnvironmentIdOrderByExecutedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<CacheEntryEntity> caches = cacheRepository
                .findByOrganizationIdAndEnvironmentIdOrderByInsertedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<BackgroundJobEntity> jobs = jobRepository
                .findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<ServiceDependencyEntity> explicitDeps = dependencyRepository
                .findByOrganizationIdAndEnvironmentId(orgId, environmentId);

        Map<String, Long> findingsByService = new LinkedHashMap<>();
        for (FindingEntity f : findings) {
            if (f.getStatus() != FindingStatus.FALSE_POSITIVE && f.getStatus() != FindingStatus.DISMISSED) {
                findingsByService.merge(f.getServiceName(), 1L, Long::sum);
            }
        }

        Map<String, Map<String, Object>> nodesById = new LinkedHashMap<>();
        Map<String, Map<String, Object>> edgesById = new LinkedHashMap<>();

        for (MonitoredServiceEntity svc : services) {
            String id = "svc:" + svc.getServiceName();
            Map<String, Object> n = new LinkedHashMap<>();
            n.put("id", id);
            n.put("label", svc.getServiceName());
            n.put("kind", "MICROSERVICE");
            n.put("operations", svc.getTotalOperations());
            n.put("activeFindings", findingsByService.getOrDefault(svc.getServiceName(), 0L));
            n.put("sdk", svc.getSdkName());
            nodesById.put(id, n);
        }

        // Observed DB dependencies from real query executions
        Map<String, Long> dbCallsByService = new LinkedHashMap<>();
        Map<String, Long> dbDiscardedByService = new LinkedHashMap<>();
        for (QueryExecutionEntity q : queries) {
            dbCallsByService.merge(q.getServiceName(), 1L, Long::sum);
            if (q.isResultDiscarded()) dbDiscardedByService.merge(q.getServiceName(), 1L, Long::sum);
        }
        if (!queries.isEmpty()) {
            nodesById.putIfAbsent("db:postgresql", Map.of(
                    "id", "db:postgresql", "label", "PostgreSQL Database", "kind", "DATABASE",
                    "operations", (long) queries.size(), "activeFindings",
                    queries.stream().filter(QueryExecutionEntity::isResultDiscarded).count()
            ));
            for (Map.Entry<String, Long> e : dbCallsByService.entrySet()) {
                String src = "svc:" + e.getKey();
                nodesById.putIfAbsent(src, Map.of("id", src, "label", e.getKey(), "kind", "MICROSERVICE", "operations", e.getValue(), "activeFindings", findingsByService.getOrDefault(e.getKey(), 0L)));
                edgesById.put(src + "->db:postgresql", Map.of(
                        "id", src + "->db:postgresql", "source", src, "target", "db:postgresql",
                        "kind", "DATABASE_QUERY", "callCount", e.getValue(),
                        "wasteCount", dbDiscardedByService.getOrDefault(e.getKey(), 0L)
                ));
            }
        }

        // Observed Cache dependencies from real cache activity
        if (!caches.isEmpty()) {
            nodesById.putIfAbsent("cache:redis", Map.of(
                    "id", "cache:redis", "label", "Distributed Cache", "kind", "CACHE",
                    "operations", (long) caches.size(), "activeFindings",
                    caches.stream().filter(CacheEntryEntity::isExpiredUnused).count()
            ));
            Map<String, Long> cacheBySvc = new LinkedHashMap<>();
            Map<String, Long> unusedBySvc = new LinkedHashMap<>();
            for (CacheEntryEntity c : caches) {
                cacheBySvc.merge(c.getServiceName(), 1L, Long::sum);
                if (c.isExpiredUnused()) unusedBySvc.merge(c.getServiceName(), 1L, Long::sum);
            }
            for (Map.Entry<String, Long> e : cacheBySvc.entrySet()) {
                String src = "svc:" + e.getKey();
                nodesById.putIfAbsent(src, Map.of("id", src, "label", e.getKey(), "kind", "MICROSERVICE", "operations", e.getValue(), "activeFindings", findingsByService.getOrDefault(e.getKey(), 0L)));
                edgesById.put(src + "->cache:redis", Map.of(
                        "id", src + "->cache:redis", "source", src, "target", "cache:redis",
                        "kind", "CACHE_OP", "callCount", e.getValue(),
                        "wasteCount", unusedBySvc.getOrDefault(e.getKey(), 0L)
                ));
            }
        }

        // Observed Background Job Queue dependencies
        if (!jobs.isEmpty()) {
            nodesById.putIfAbsent("queue:background-jobs", Map.of(
                    "id", "queue:background-jobs", "label", "Async Job Queue", "kind", "QUEUE",
                    "operations", (long) jobs.size(), "activeFindings",
                    jobs.stream().filter(j -> "ORPHANED".equals(j.getState())).count()
            ));
            Map<String, Long> jobBySvc = new LinkedHashMap<>();
            Map<String, Long> orphanBySvc = new LinkedHashMap<>();
            for (BackgroundJobEntity j : jobs) {
                jobBySvc.merge(j.getServiceName(), 1L, Long::sum);
                if ("ORPHANED".equals(j.getState())) orphanBySvc.merge(j.getServiceName(), 1L, Long::sum);
            }
            for (Map.Entry<String, Long> e : jobBySvc.entrySet()) {
                String src = "svc:" + e.getKey();
                nodesById.putIfAbsent(src, Map.of("id", src, "label", e.getKey(), "kind", "MICROSERVICE", "operations", e.getValue(), "activeFindings", findingsByService.getOrDefault(e.getKey(), 0L)));
                edgesById.put(src + "->queue:background-jobs", Map.of(
                        "id", src + "->queue:background-jobs", "source", src, "target", "queue:background-jobs",
                        "kind", "ASYNC_JOB", "callCount", e.getValue(),
                        "wasteCount", orphanBySvc.getOrDefault(e.getKey(), 0L)
                ));
            }
        }

        // Explicit observed service-to-service dependencies
        for (ServiceDependencyEntity dep : explicitDeps) {
            String src = "svc:" + dep.getSourceService();
            String tgt = dep.getTargetType().toLowerCase() + ":" + dep.getTargetName();
            nodesById.putIfAbsent(src, Map.of("id", src, "label", dep.getSourceService(), "kind", "MICROSERVICE", "operations", dep.getCallCount(), "activeFindings", findingsByService.getOrDefault(dep.getSourceService(), 0L)));
            nodesById.putIfAbsent(tgt, Map.of("id", tgt, "label", dep.getTargetName(), "kind", dep.getTargetType(), "operations", dep.getCallCount(), "activeFindings", findingsByService.getOrDefault(dep.getTargetName(), 0L)));
            edgesById.put(src + "->" + tgt, Map.of(
                    "id", src + "->" + tgt, "source", src, "target", tgt,
                    "kind", dep.getEdgeKind(), "callCount", dep.getCallCount(), "wasteCount", 0L
            ));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environmentId", env.getId());
        out.put("observedAt", Instant.now().toString());
        out.put("nodes", new ArrayList<>(nodesById.values()));
        out.put("edges", new ArrayList<>(edgesById.values()));
        return out;
    }

    public List<Map<String, Object>> getServiceProfiles(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        String orgId = env.getOrganizationId();

        List<MonitoredServiceEntity> services = serviceRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastSeenAtDesc(orgId, environmentId);
        List<ComputationEntity> comps = computationRepository
                .findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(orgId, environmentId, PageRequest.of(0, 200));
        List<FindingEntity> findings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(orgId, environmentId, PageRequest.of(0, 200));

        List<Map<String, Object>> profiles = new ArrayList<>();
        for (MonitoredServiceEntity svc : services) {
            List<ComputationEntity> svcComps = comps.stream()
                    .filter(c -> svc.getServiceName().equals(c.getServiceName())).toList();
            List<FindingEntity> svcFindings = findings.stream()
                    .filter(f -> svc.getServiceName().equals(f.getServiceName()))
                    .filter(f -> f.getStatus() != FindingStatus.FALSE_POSITIVE && f.getStatus() != FindingStatus.DISMISSED)
                    .toList();

            List<Long> durations = svcComps.stream()
                    .map(ComputationEntity::getDurationMs)
                    .filter(d -> d != null && d >= 0)
                    .sorted().toList();

            long totalCpuMs = svcComps.stream().mapToLong(c -> c.getMeasuredCpuMs() != null ? c.getMeasuredCpuMs() : 0L).sum();
            long avoidableCpuMs = svcFindings.stream().mapToLong(f -> f.getAvoidableCpuMs() != null ? f.getAvoidableCpuMs() : 0L).sum();
            long completeCount = svcComps.stream().filter(c -> "COMPLETE".equals(c.getTelemetryCompleteness())).count();

            Map<String, Long> wasteByCategory = new LinkedHashMap<>();
            for (FindingEntity f : svcFindings) {
                wasteByCategory.merge(f.getCategory(), 1L, Long::sum);
            }

            Map<String, Object> profile = new LinkedHashMap<>();
            profile.put("serviceName", svc.getServiceName());
            profile.put("sdkName", svc.getSdkName());
            profile.put("sdkVersion", svc.getSdkVersion());
            profile.put("lastSeenAt", svc.getLastSeenAt());
            profile.put("totalOperations", svc.getTotalOperations());
            profile.put("observedSampleCount", svcComps.size());
            profile.put("p50LatencyMs", percentile(durations, 0.50));
            profile.put("p95LatencyMs", percentile(durations, 0.95));
            profile.put("totalMeasuredCpuMs", totalCpuMs);
            profile.put("avoidableCpuMs", avoidableCpuMs);
            profile.put("efficiencyScore", totalCpuMs > 0 ? Math.max(0.0, 1.0 - Math.min(1.0, (double) avoidableCpuMs / totalCpuMs)) : null);
            profile.put("instrumentationCoverage", svcComps.isEmpty() ? null : (double) completeCount / svcComps.size());
            profile.put("activeFindings", svcFindings.size());
            profile.put("wasteByCategory", wasteByCategory);
            profiles.add(profile);
        }
        return profiles;
    }

    private Long percentile(List<Long> sorted, double p) {
        if (sorted == null || sorted.isEmpty()) return null;
        int idx = (int) Math.ceil(p * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, idx)));
    }
}
