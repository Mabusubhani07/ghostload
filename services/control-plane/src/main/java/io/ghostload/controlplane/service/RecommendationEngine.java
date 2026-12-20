package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.RecommendationEntity;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.RecommendationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RecommendationEngine {

    private final TenantAccessService tenantAccessService;
    private final FindingRepository findingRepository;
    private final RecommendationRepository recommendationRepository;

    public RecommendationEngine(TenantAccessService tenantAccessService,
                                FindingRepository findingRepository,
                                RecommendationRepository recommendationRepository) {
        this.tenantAccessService = tenantAccessService;
        this.findingRepository = findingRepository;
        this.recommendationRepository = recommendationRepository;
    }

    @Transactional
    public List<RecommendationEntity> listAndGenerate(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        List<FindingEntity> findings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(env.getOrganizationId(), env.getId(), PageRequest.of(0, 100));

        for (FindingEntity f : findings) {
            if (f.getStatus() == FindingStatus.FALSE_POSITIVE || f.getStatus() == FindingStatus.DISMISSED) continue;
            if (recommendationRepository.findByFindingId(f.getId()).isPresent()) continue;
            recommendationRepository.save(buildRecommendation(f));
        }

        return recommendationRepository
                .findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(env.getOrganizationId(), env.getId());
    }

    private RecommendationEntity buildRecommendation(FindingEntity f) {
        RecommendationEntity r = new RecommendationEntity();
        r.setId(UUID.randomUUID().toString());
        r.setOrganizationId(f.getOrganizationId());
        r.setEnvironmentId(f.getEnvironmentId());
        r.setFindingId(f.getId());
        r.setStatus("PROPOSED");
        r.setCreatedAt(Instant.now());

        switch (f.getRuleId()) {
            case "GL-RULE-001" -> {
                r.setActionType("REQUEST_CANCELLATION_PROPAGATION");
                r.setTitle("Propagate client disconnect cancellation in " + f.getOperationName());
                r.setRootCause("Worker thread continues executing compute/DB work after client socket disconnect.");
                r.setTechnicalExplanation(f.getSummary());
                r.setProposedImplementation("Attach Servlet AsyncListener / CancellationToken check inside loops and call JDBC Statement.cancel() on disconnect.");
                r.setExpectedImpact("Eliminates ~" + (f.getPostCancelDurationMs() != null ? f.getPostCancelDurationMs() : 0) + "ms wall time and "
                        + (f.getAvoidableCpuMs() != null ? f.getAvoidableCpuMs() : 0) + "ms CPU per abandoned request.");
                r.setAssumptions("Endpoint is read-only and has no undeclared mandatory side effects.");
                r.setOperationalRisk("LOW");
                r.setValidationProcedure("Re-run abandoned request scenario and verify postCancelDurationMs < 50ms with zero GL-RULE-001 findings.");
                r.setRollbackProcedure("Disable cancellation-propagation feature flag or revert handler commit.");
            }
            case "GL-RULE-002" -> {
                r.setActionType("REQUEST_COALESCING");
                r.setTitle("Enable single-flight request coalescing for " + f.getOperationName());
                r.setRootCause("Concurrent equivalent requests recompute identical results for the same dataVersion.");
                r.setTechnicalExplanation(f.getSummary());
                r.setProposedImplementation("Use an in-flight CompletableFuture coalescing map keyed by (equivalenceKey, dataVersion) with bounded TTL.");
                r.setExpectedImpact("Reduces duplicate CPU work by 60–75% during traffic bursts.");
                r.setAssumptions("All callers sharing (equivalenceKey, dataVersion) can safely share immutable responses.");
                r.setOperationalRisk("LOW");
                r.setValidationProcedure("Execute 4 concurrent identical requests and verify only 1 backend execution occurs.");
                r.setRollbackProcedure("Bypass coalescing cache via configuration toggle.");
            }
            case "GL-RULE-003" -> {
                r.setActionType("BACKGROUND_JOB_VALIDATION");
                r.setTitle("Validate originating entity state before executing " + f.getOperationName());
                r.setRootCause("Queued background job runs even after its parent order/operation was invalidated.");
                r.setTechnicalExplanation(f.getSummary());
                r.setProposedImplementation("Check parent entity cancellation/invalidation state at job start and short-circuit non-compensation jobs.");
                r.setExpectedImpact("Prevents 100% of post-cancellation orphan worker CPU execution.");
                r.setAssumptions("Compensation, refund, and audit jobs remain explicitly tagged compensationOrAudit=true.");
                r.setOperationalRisk("MEDIUM");
                r.setValidationProcedure("Cancel parent order while job is queued and confirm job state transitions to INVALIDATED without executing.");
                r.setRollbackProcedure("Disable pre-execution state guard flag.");
            }
            case "GL-RULE-004" -> {
                r.setActionType("CACHE_TTL_AND_LAZY_LOADING");
                r.setTitle("Switch unused cache pre-warming to lazy read-through in " + f.getServiceName());
                r.setRootCause("Large payloads are eagerly cached and expire with zero hits.");
                r.setTechnicalExplanation(f.getSummary());
                r.setProposedImplementation("Replace eager cache fill with lazy read-through caching and reduce TTL for low-reuse keys.");
                r.setExpectedImpact("Reclaims wasted Redis/JVM cache memory and eliminates unused fill CPU.");
                r.setAssumptions("First-request cold read latency remains within SLO.");
                r.setOperationalRisk("LOW");
                r.setValidationProcedure("Monitor /cache for zero unused expirations and confirm p95 latency stays within SLO.");
                r.setRollbackProcedure("Re-enable scheduled pre-warming task.");
            }
            case "GL-RULE-005" -> {
                r.setActionType("QUERY_BATCHING_AND_PAGINATION");
                r.setTitle("Eliminate discarded / N+1 SQL queries in " + f.getOperationName());
                r.setRootCause("Expensive read queries are discarded, over-fetched, or executed inside loops (N+1).");
                r.setTechnicalExplanation(f.getSummary());
                r.setProposedImplementation("Replace N+1 loops with batched IN (...) queries, push LIMIT/predicates to SQL, and defer reads until preconditions pass.");
                r.setExpectedImpact("Reduces DB execution time and row transfer volume substantially.");
                r.setAssumptions("Normalized query semantics remain equivalent under batched execution.");
                r.setOperationalRisk("MEDIUM");
                r.setValidationProcedure("Inspect /database after rollout to confirm query count per operation drops to 1 and discarded queries drop to 0.");
                r.setRollbackProcedure("Revert repository query change.");
            }
            default -> {
                r.setActionType("RETRY_BUDGET_AND_IDEMPOTENCY");
                r.setTitle("Enforce idempotency short-circuiting and retry limits in " + f.getOperationName());
                r.setRootCause("Retries amplify load or re-execute operations whose idempotencyKey already succeeded.");
                r.setTechnicalExplanation(f.getSummary());
                r.setProposedImplementation("Cap client retries at <=2 with exponential backoff + jitter and persist idempotency keys on receivers.");
                r.setExpectedImpact("Eliminates retry storms and duplicate post-success compute.");
                r.setAssumptions("Callers supply stable idempotency keys per logical mutation.");
                r.setOperationalRisk("MEDIUM");
                r.setValidationProcedure("Replay duplicate idempotencyKey and confirm cached response is returned without re-execution.");
                r.setRollbackProcedure("Restore prior retry policy configuration.");
            }
        }
        return r;
    }
}
