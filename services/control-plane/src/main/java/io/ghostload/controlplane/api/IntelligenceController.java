package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.BackgroundJobEntity;
import io.ghostload.controlplane.domain.CacheEntryEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.QueryExecutionEntity;
import io.ghostload.controlplane.repository.BackgroundJobRepository;
import io.ghostload.controlplane.repository.CacheEntryRepository;
import io.ghostload.controlplane.repository.QueryExecutionRepository;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/intelligence")
public class IntelligenceController {

    private final TenantAccessService tenantAccessService;
    private final QueryExecutionRepository queryRepository;
    private final CacheEntryRepository cacheRepository;
    private final BackgroundJobRepository jobRepository;

    public IntelligenceController(TenantAccessService tenantAccessService,
                                  QueryExecutionRepository queryRepository,
                                  CacheEntryRepository cacheRepository,
                                  BackgroundJobRepository jobRepository) {
        this.tenantAccessService = tenantAccessService;
        this.queryRepository = queryRepository;
        this.cacheRepository = cacheRepository;
        this.jobRepository = jobRepository;
    }

    @GetMapping("/database")
    public Map<String, Object> databaseIntelligence(@AuthenticationPrincipal AuthenticatedUser user,
                                                    @RequestParam String environmentId,
                                                    @RequestParam(defaultValue = "100") int limit) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        List<QueryExecutionEntity> queries = queryRepository
                .findByOrganizationIdAndEnvironmentIdOrderByExecutedAtDesc(
                        env.getOrganizationId(), env.getId(), PageRequest.of(0, Math.max(1, Math.min(200, limit))));

        long discardedCount = queries.stream().filter(QueryExecutionEntity::isResultDiscarded).count();
        long totalExecMs = queries.stream().mapToLong(QueryExecutionEntity::getExecutionTimeMs).sum();
        long discardedExecMs = queries.stream().filter(QueryExecutionEntity::isResultDiscarded)
                .mapToLong(QueryExecutionEntity::getExecutionTimeMs).sum();
        long totalRowsReturned = queries.stream().mapToLong(QueryExecutionEntity::getRowsReturned).sum();
        long totalRowsUsed = queries.stream().mapToLong(QueryExecutionEntity::getRowsUsed).sum();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environmentId", env.getId());
        out.put("measuredAt", Instant.now().toString());
        out.put("totalQueries", queries.size());
        out.put("discardedQueries", discardedCount);
        out.put("totalExecutionTimeMs", totalExecMs);
        out.put("discardedExecutionTimeMs", discardedExecMs);
        out.put("totalRowsReturned", totalRowsReturned);
        out.put("totalRowsUsed", totalRowsUsed);
        out.put("rowUtilization", totalRowsReturned > 0 ? (double) totalRowsUsed / (double) totalRowsReturned : null);
        out.put("queries", queries);
        return out;
    }

    @GetMapping("/cache")
    public Map<String, Object> cacheIntelligence(@AuthenticationPrincipal AuthenticatedUser user,
                                                 @RequestParam String environmentId,
                                                 @RequestParam(defaultValue = "100") int limit) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        List<CacheEntryEntity> entries = cacheRepository
                .findByOrganizationIdAndEnvironmentIdOrderByInsertedAtDesc(
                        env.getOrganizationId(), env.getId(), PageRequest.of(0, Math.max(1, Math.min(200, limit))));

        long unusedExpirations = entries.stream().filter(CacheEntryEntity::isExpiredUnused).count();
        long totalHits = entries.stream().mapToLong(CacheEntryEntity::getHitCount).sum();
        long totalMisses = entries.stream().mapToLong(CacheEntryEntity::getMissCount).sum();
        long wastedFillCostMs = entries.stream().filter(CacheEntryEntity::isExpiredUnused)
                .mapToLong(CacheEntryEntity::getFillCostMs).sum();
        long wastedBytes = entries.stream().filter(CacheEntryEntity::isExpiredUnused)
                .mapToLong(CacheEntryEntity::getSizeBytes).sum();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environmentId", env.getId());
        out.put("measuredAt", Instant.now().toString());
        out.put("totalEntries", entries.size());
        out.put("unusedExpirations", unusedExpirations);
        out.put("totalHits", totalHits);
        out.put("totalMisses", totalMisses);
        out.put("hitRatio", (totalHits + totalMisses) > 0 ? (double) totalHits / (double) (totalHits + totalMisses) : null);
        out.put("wastedFillCostMs", wastedFillCostMs);
        out.put("wastedBytes", wastedBytes);
        out.put("entries", entries);
        return out;
    }

    @GetMapping("/jobs")
    public Map<String, Object> backgroundJobs(@AuthenticationPrincipal AuthenticatedUser user,
                                              @RequestParam String environmentId,
                                              @RequestParam(defaultValue = "100") int limit) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        List<BackgroundJobEntity> jobs = jobRepository
                .findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(
                        env.getOrganizationId(), env.getId(), PageRequest.of(0, Math.max(1, Math.min(200, limit))));

        long orphanedCount = jobs.stream().filter(j -> "ORPHANED".equals(j.getState())).count();
        long invalidatedCount = jobs.stream().filter(j -> "INVALIDATED".equals(j.getState())).count();
        long completedCount = jobs.stream().filter(j -> "COMPLETED".equals(j.getState())).count();
        long compensationCount = jobs.stream().filter(BackgroundJobEntity::isCompensationOrAudit).count();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environmentId", env.getId());
        out.put("measuredAt", Instant.now().toString());
        out.put("totalJobs", jobs.size());
        out.put("orphanedJobs", orphanedCount);
        out.put("invalidatedJobs", invalidatedCount);
        out.put("completedJobs", completedCount);
        out.put("compensationJobs", compensationCount);
        out.put("jobs", jobs);
        return out;
    }
}
