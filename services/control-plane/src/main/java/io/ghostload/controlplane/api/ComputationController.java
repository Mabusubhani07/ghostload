package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.repository.BackgroundJobRepository;
import io.ghostload.controlplane.repository.CacheEntryRepository;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.ComputationResultRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.LifecycleEventRepository;
import io.ghostload.controlplane.repository.LineageEdgeRepository;
import io.ghostload.controlplane.repository.LineageNodeRepository;
import io.ghostload.controlplane.repository.QueryExecutionRepository;
import io.ghostload.controlplane.repository.TelemetrySpanRepository;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/computations")
public class ComputationController {

    private final TenantAccessService tenantAccessService;
    private final ComputationRepository computationRepository;
    private final ComputationResultRepository resultRepository;
    private final BackgroundJobRepository jobRepository;
    private final CacheEntryRepository cacheRepository;
    private final QueryExecutionRepository queryRepository;
    private final LineageNodeRepository nodeRepository;
    private final LineageEdgeRepository edgeRepository;
    private final LifecycleEventRepository lifecycleEventRepository;
    private final TelemetrySpanRepository spanRepository;
    private final FindingRepository findingRepository;

    public ComputationController(TenantAccessService tenantAccessService,
                                 ComputationRepository computationRepository,
                                 ComputationResultRepository resultRepository,
                                 BackgroundJobRepository jobRepository,
                                 CacheEntryRepository cacheRepository,
                                 QueryExecutionRepository queryRepository,
                                 LineageNodeRepository nodeRepository,
                                 LineageEdgeRepository edgeRepository,
                                 LifecycleEventRepository lifecycleEventRepository,
                                 TelemetrySpanRepository spanRepository,
                                 FindingRepository findingRepository) {
        this.tenantAccessService = tenantAccessService;
        this.computationRepository = computationRepository;
        this.resultRepository = resultRepository;
        this.jobRepository = jobRepository;
        this.cacheRepository = cacheRepository;
        this.queryRepository = queryRepository;
        this.nodeRepository = nodeRepository;
        this.edgeRepository = edgeRepository;
        this.lifecycleEventRepository = lifecycleEventRepository;
        this.spanRepository = spanRepository;
        this.findingRepository = findingRepository;
    }

    @GetMapping
    public List<ComputationEntity> list(@AuthenticationPrincipal AuthenticatedUser user,
                                        @RequestParam String environmentId,
                                        @RequestParam(defaultValue = "50") int limit) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        int bounded = Math.max(1, Math.min(200, limit));
        return computationRepository.findByOrganizationIdAndEnvironmentIdOrderByUpdatedAtDesc(
                env.getOrganizationId(), env.getId(), PageRequest.of(0, bounded));
    }

    @GetMapping("/{computationId}")
    public Map<String, Object> detail(@AuthenticationPrincipal AuthenticatedUser user,
                                      @PathVariable String computationId) {
        ComputationEntity comp = computationRepository.findById(computationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMPUTATION_NOT_FOUND", "Computation not found."));
        tenantAccessService.requireMembership(user, comp.getOrganizationId());
        return buildComputationBundle(comp);
    }

    @GetMapping("/{computationId}/lineage")
    public Map<String, Object> lineage(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable String computationId) {
        ComputationEntity comp = computationRepository.findById(computationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMPUTATION_NOT_FOUND", "Computation not found."));
        tenantAccessService.requireMembership(user, comp.getOrganizationId());
        return Map.of(
                "computationId", comp.getId(),
                "nodes", nodeRepository.findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(comp.getId(), comp.getOrganizationId()),
                "edges", edgeRepository.findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(comp.getId(), comp.getOrganizationId())
        );
    }

    @GetMapping("/{computationId}/impact")
    public Map<String, Object> impact(@AuthenticationPrincipal AuthenticatedUser user,
                                      @PathVariable String computationId) {
        ComputationEntity comp = computationRepository.findById(computationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMPUTATION_NOT_FOUND", "Computation not found."));
        tenantAccessService.requireMembership(user, comp.getOrganizationId());

        List<ComputationEntity> ancestors = new ArrayList<>();
        String cursor = comp.getParentComputationId();
        int guard = 0;
        while (cursor != null && guard++ < 10) {
            ComputationEntity parent = computationRepository.findByIdAndOrganizationId(cursor, comp.getOrganizationId()).orElse(null);
            if (parent == null) break;
            ancestors.add(parent);
            cursor = parent.getParentComputationId();
        }

        List<ComputationEntity> downstream = computationRepository
                .findByParentComputationIdAndOrganizationId(comp.getId(), comp.getOrganizationId());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("computationId", comp.getId());
        out.put("ancestors", ancestors);
        out.put("downstream", downstream);
        out.put("results", resultRepository.findByComputationIdAndOrganizationIdOrderByProducedAtAsc(comp.getId(), comp.getOrganizationId()));
        out.put("linkedJobs", jobRepository.findByOriginComputationIdOrExecutionComputationId(comp.getId(), comp.getId()));
        return out;
    }

    private Map<String, Object> buildComputationBundle(ComputationEntity comp) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("computation", comp);
        map.put("nodes", nodeRepository.findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(comp.getId(), comp.getOrganizationId()));
        map.put("edges", edgeRepository.findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(comp.getId(), comp.getOrganizationId()));
        map.put("lifecycleEvents", lifecycleEventRepository.findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(comp.getId(), comp.getOrganizationId()));
        map.put("spans", spanRepository.findByComputationIdAndOrganizationIdOrderByStartTimeAsc(comp.getId(), comp.getOrganizationId()));
        map.put("findings", findingRepository.findByComputationIdAndOrganizationId(comp.getId(), comp.getOrganizationId()));
        map.put("results", resultRepository.findByComputationIdAndOrganizationIdOrderByProducedAtAsc(comp.getId(), comp.getOrganizationId()));
        map.put("linkedJobs", jobRepository.findByOriginComputationIdOrExecutionComputationId(comp.getId(), comp.getId()));
        map.put("queries", queryRepository.findByComputationIdAndOrganizationIdOrderByExecutedAtAsc(comp.getId(), comp.getOrganizationId()));
        map.put("cacheEntries", cacheRepository.findByComputationIdAndOrganizationId(comp.getId(), comp.getOrganizationId()));
        return map;
    }
}
