package io.ghostload.controlplane.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.ghostload.contracts.v1.LifecycleBatchV1;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.contracts.v1.LifecycleEventV1;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.domain.BenchmarkExperimentEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.repository.BenchmarkExperimentRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.service.AuditService;
import io.ghostload.controlplane.service.TelemetryIngestionService;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Reproducible E-Commerce Benchmark Laboratory & Independent Ground-Truth Evaluator (Phase 7).
 * Executes all 11 logical e-commerce services and 10 labelled scenarios in BASELINE or OPTIMIZED mode
 * using real CPU computation and genuine telemetry ingestion. Detection rules NEVER read ground-truth labels.
 */
@RestController
@RequestMapping("/api/v1/benchmarks")
public class BenchmarkController {

    private final TenantAccessService tenantAccessService;
    private final TelemetryIngestionService ingestionService;
    private final FindingRepository findingRepository;
    private final BenchmarkExperimentRepository benchmarkRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public BenchmarkController(TenantAccessService tenantAccessService,
                               TelemetryIngestionService ingestionService,
                               FindingRepository findingRepository,
                               BenchmarkExperimentRepository benchmarkRepository,
                               AuditService auditService,
                               ObjectMapper objectMapper) {
        this.tenantAccessService = tenantAccessService;
        this.ingestionService = ingestionService;
        this.findingRepository = findingRepository;
        this.benchmarkRepository = benchmarkRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public record RunBenchmarkRequest(String name, String mode, Long seed) {}

    @GetMapping("/experiments")
    public List<BenchmarkExperimentEntity> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                @RequestParam String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return benchmarkRepository.findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(env.getOrganizationId(), env.getId());
    }

    @PostMapping("/run")
    @ResponseStatus(HttpStatus.CREATED)
    public BenchmarkExperimentEntity runExperiment(@AuthenticationPrincipal AuthenticatedUser user,
                                                   @RequestParam String environmentId,
                                                   @RequestBody(required = false) RunBenchmarkRequest req) throws Exception {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        String mode = (req != null && req.mode() != null && "OPTIMIZED".equalsIgnoreCase(req.mode()))
                ? "OPTIMIZED" : "BASELINE";
        long seed = (req != null && req.seed() != null) ? req.seed() : 42L;
        String expName = (req != null && req.name() != null && !req.name().isBlank())
                ? req.name().trim() : "E-Commerce 11-Service " + mode + " (seed=" + seed + ")";

        Random rng = new Random(seed);
        String runTag = "run-" + seed + "-" + UUID.randomUUID().toString().substring(0, 6);
        IngestionPrincipal syntheticScope = new IngestionPrincipal(
                "benchmark-runner", env.getOrganizationId(), env.getProjectId(), env.getId(), "lab_bench");

        Instant startedAt = Instant.now();
        long wallStart = System.currentTimeMillis();
        boolean optimized = "OPTIMIZED".equals(mode);

        // Ground-truth scenario definitions across the 11 e-commerce services.
        // Detection engine NEVER sees this map; used exclusively after ingestion for precision/recall evaluation.
        record GroundTruthCase(String id, String service, String operation, String expectedRuleOrNull) {}
        List<GroundTruthCase> cases = List.of(
                new GroundTruthCase("S1", "search-service", "GET /ecom/search/faceted-" + runTag, optimized ? null : "GL-RULE-001"),
                new GroundTruthCase("S2", "product-catalog-service", "GET /ecom/catalog/price-matrix-" + runTag, optimized ? null : "GL-RULE-002"),
                new GroundTruthCase("S3", "recommendation-service", "JOB ecom-reco-" + runTag, optimized ? null : "GL-RULE-003"),
                new GroundTruthCase("S4", "shopping-cart-service", "CACHE /ecom/cart-snapshot-" + runTag, optimized ? null : "GL-RULE-004"),
                new GroundTruthCase("S5", "inventory-service", "GET /ecom/inventory/deep-scan-" + runTag, optimized ? null : "GL-RULE-005"),
                new GroundTruthCase("S6", "sandbox-payment-service", "POST /ecom/sandbox-pay/capture-" + runTag, optimized ? null : "GL-RULE-006"),
                new GroundTruthCase("S7", "api-gateway", "GET /ecom/gateway/health-route-" + runTag, null),
                new GroundTruthCase("S8", "user-service", "GET /ecom/users/profile-" + runTag, null),
                new GroundTruthCase("S9", "notification-service", "JOB ecom-audit-notify-" + runTag, null),
                new GroundTruthCase("S10", "order-service", "POST /ecom/orders/critical-commit-" + runTag, null),
                new GroundTruthCase("S11", "background-worker-service", "JOB ecom-ledger-cleanup-" + runTag, null)
        );

        long totalCpuMs = 0L;
        long totalAvoidableCpuMs = 0L;
        Instant t = Instant.now();

        // Execute real CPU work & emit real semantic telemetry for each of the 11 services
        // S1: search-service abandoned request
        long s1Work = burnCpu(optimized ? 15 : 40 + rng.nextInt(10));
        totalCpuMs += s1Work;
        if (!optimized) totalAvoidableCpuMs += Math.max(0, s1Work - 10);
        String op1 = "op-s1-" + runTag;
        ingest(syntheticScope, List.of(
                ev(runTag + "-s1-1", LifecycleEventType.OPERATION_STARTED, t, "search-service", op1, cases.get(0).operation(), null, null, null, null, null, null, null, false, null, 0L, null, null, null, null, null, null, null, null, null, null, null, null),
                ev(runTag + "-s1-2", LifecycleEventType.OPERATION_CANCELLED, t.plusMillis(100), "search-service", op1, cases.get(0).operation(), null, null, null, null, null, null, "CLIENT_DISCONNECTED", false, 100L, 10L, null, null, null, null, null, null, null, null, null, null, null, null),
                ev(runTag + "-s1-3", LifecycleEventType.RESULT_DISCARDED, t.plusMillis(optimized ? 115 : 650), "search-service", op1, cases.get(0).operation(), "r1", null, null, null, null, null, "CLIENT_GONE", false, null, null, null, null, null, null, null, null, null, null, null, null, null, null),
                ev(runTag + "-s1-4", LifecycleEventType.OPERATION_COMPLETED, t.plusMillis(optimized ? 120 : 660), "search-service", op1, cases.get(0).operation(), null, null, null, null, null, null, null, false, optimized ? 120L : 660L, optimized ? 15L : Math.max(25L, s1Work), null, null, null, null, null, null, null, null, null, null, null, null)
        ));

        // S2: product-catalog-service duplicate burst (baseline: 4 identical; optimized: coalesced to 1)
        int dupRuns = optimized ? 1 : 4;
        for (int i = 0; i < dupRuns; i++) {
            long c = burnCpu(12);
            totalCpuMs += c;
            if (!optimized && i > 0) totalAvoidableCpuMs += c;
            String op2 = "op-s2-" + i + "-" + runTag;
            ingest(syntheticScope, List.of(
                    ev(runTag + "-s2-s" + i, LifecycleEventType.OPERATION_STARTED, t.plusMillis(i * 40L), "product-catalog-service", op2, cases.get(1).operation(), null, null, null, null, null, null, null, false, null, 0L, "ecom:matrix:" + runTag, "v1", null, null, null, null, null, null, null, null, null, null),
                    ev(runTag + "-s2-c" + i, LifecycleEventType.OPERATION_COMPLETED, t.plusMillis(i * 40L + 30), "product-catalog-service", op2, cases.get(1).operation(), null, null, null, null, null, null, null, false, 30L, c, "ecom:matrix:" + runTag, "v1", null, null, null, null, null, null, null, null, null, null)
            ));
        }

        // S3: recommendation-service orphan background job (optimized: stops cleanly before executing)
        String j3 = "job-s3-" + runTag;
        long c3 = optimized ? 0L : burnCpu(20);
        totalCpuMs += c3;
        if (!optimized) totalAvoidableCpuMs += c3;
        List<LifecycleEventV1> s3Events = new ArrayList<>();
        s3Events.add(ev(runTag + "-s3-1", LifecycleEventType.BACKGROUND_JOB_REGISTERED, t, "recommendation-service", "op-s3-orig-" + runTag, cases.get(2).operation(), null, null, j3, null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, false, null, null));
        s3Events.add(ev(runTag + "-s3-2", LifecycleEventType.BACKGROUND_JOB_INVALIDATED, t.plusMillis(20), "recommendation-service", "op-s3-orig-" + runTag, cases.get(2).operation(), null, null, j3, null, null, null, "ORDER_CANCELLED", false, null, null, null, null, null, null, null, null, null, null, null, false, null, null));
        if (!optimized) {
            s3Events.add(ev(runTag + "-s3-3", LifecycleEventType.BACKGROUND_JOB_STARTED, t.plusMillis(40), "recommendation-service", "op-s3-run-" + runTag, cases.get(2).operation(), null, null, j3, null, null, null, null, false, null, 0L, null, null, null, null, null, null, null, null, null, false, null, null));
            s3Events.add(ev(runTag + "-s3-4", LifecycleEventType.BACKGROUND_JOB_COMPLETED, t.plusMillis(240), "recommendation-service", "op-s3-run-" + runTag, cases.get(2).operation(), null, null, j3, null, null, null, null, false, 200L, c3, null, null, null, null, null, null, null, null, null, false, null, null));
        }
        ingest(syntheticScope, s3Events);

        // S4: shopping-cart-service unused cache expiration (optimized: cache entry accessed before expiry)
        String ck4 = "cart_snap_" + runTag;
        List<LifecycleEventV1> s4Events = new ArrayList<>();
        s4Events.add(ev(runTag + "-s4-1", LifecycleEventType.CACHE_INSERTED, t, "shopping-cart-service", "op-s4-" + runTag, cases.get(3).operation(), null, null, null, null, null, ck4, null, false, 150L, null, null, null, null, 60_000L, 1_048_576L, null, null, null, null, null, null, null));
        if (optimized) {
            s4Events.add(new LifecycleEventV1("1.0", runTag + "-s4-hit", LifecycleEventType.CACHE_ACCESSED, t.plusMillis(50), "shopping-cart-service", "op-s4-" + runTag, cases.get(3).operation(), null, null, null, null, null, null, null, null, ck4, null, false, null, null, null, Map.of("cache.hit", "true")));
        }
        s4Events.add(ev(runTag + "-s4-2", LifecycleEventType.CACHE_EXPIRED, t.plusMillis(300), "shopping-cart-service", "op-s4-" + runTag, cases.get(3).operation(), null, null, null, null, null, ck4, "TTL_EXPIRED", false, null, null, null, null, null, null, null, null, null, null, null, null, null, null));
        ingest(syntheticScope, s4Events);

        // S5: inventory-service discarded query (optimized: query result consumed)
        ingest(syntheticScope, List.of(
                ev(runTag + "-s5-1", LifecycleEventType.QUERY_EXECUTED, t, "inventory-service", "op-s5-" + runTag, cases.get(4).operation(), null, null, null, null, null, null, null, false, optimized ? 25L : 210L, null, null, null, null, null, null, "SELECT * FROM inventory_levels WHERE warehouse = ? -- " + runTag, optimized ? 20 : 2000, optimized ? 20 : 0, false, null, null, !optimized)
        ));

        // S6: sandbox-payment-service post-success retry storm (optimized: no post-success duplicate retry)
        String idem6 = "idem-s6-" + runTag;
        List<LifecycleEventV1> s6Events = new ArrayList<>();
        s6Events.add(ev(runTag + "-s6-1", LifecycleEventType.OPERATION_STARTED, t, "sandbox-payment-service", "op-s6a-" + runTag, cases.get(5).operation(), null, null, null, null, idem6, null, null, false, null, 0L, null, null, 0, null, null, null, null, null, null, null, null, null));
        s6Events.add(ev(runTag + "-s6-2", LifecycleEventType.OUTCOME_ACHIEVED, t.plusMillis(30), "sandbox-payment-service", "op-s6a-" + runTag, cases.get(5).operation(), "pay-ok", null, null, null, idem6, null, null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null));
        s6Events.add(ev(runTag + "-s6-3", LifecycleEventType.OPERATION_COMPLETED, t.plusMillis(35), "sandbox-payment-service", "op-s6a-" + runTag, cases.get(5).operation(), null, null, null, null, idem6, null, null, false, 35L, 12L, null, null, null, null, null, null, null, null, null, null, null, null));
        if (!optimized) {
            long c6 = burnCpu(15);
            totalCpuMs += c6;
            totalAvoidableCpuMs += c6;
            s6Events.add(ev(runTag + "-s6-4", LifecycleEventType.OPERATION_STARTED, t.plusMillis(80), "sandbox-payment-service", "op-s6b-" + runTag, cases.get(5).operation(), null, null, null, null, idem6, null, null, false, null, 0L, null, null, 3, null, null, null, null, null, null, null, null, null));
            s6Events.add(ev(runTag + "-s6-5", LifecycleEventType.OPERATION_RETRIED, t.plusMillis(85), "sandbox-payment-service", "op-s6b-" + runTag, cases.get(5).operation(), null, null, null, null, idem6, null, "CLIENT_RETRY_STORM", false, 5L, c6, null, null, 3, null, null, null, null, null, null, null, null, null));
        }
        ingest(syntheticScope, s6Events);

        // S7–S11: Legitimate / False-Positive Control workloads across the remaining 5 e-commerce services
        for (int idx = 6; idx < cases.size(); idx++) {
            GroundTruthCase tc = cases.get(idx);
            long c = burnCpu(8);
            totalCpuMs += c;
            String opId = "op-" + tc.id().toLowerCase(Locale.ROOT) + "-" + runTag;
            boolean mandatory = "S10".equals(tc.id());
            boolean compJob = "S9".equals(tc.id()) || "S11".equals(tc.id());
            List<LifecycleEventV1> evs = new ArrayList<>();
            evs.add(ev(runTag + "-" + tc.id() + "-1", LifecycleEventType.OPERATION_STARTED, t, tc.service(), opId, tc.operation(), null, null, null, null, null, null, null, mandatory, null, 0L, null, null, null, null, null, null, null, null, null, compJob, null, null));
            if (mandatory) {
                evs.add(ev(runTag + "-" + tc.id() + "-cancel", LifecycleEventType.OPERATION_CANCELLED, t.plusMillis(40), tc.service(), opId, tc.operation(), null, null, null, null, null, null, "CLIENT_DISCONNECTED", true, 40L, 4L, null, null, null, null, null, null, null, null, null, false, null, null));
                evs.add(ev(runTag + "-" + tc.id() + "-out", LifecycleEventType.OUTCOME_ACHIEVED, t.plusMillis(450), tc.service(), opId, tc.operation(), "order-committed", null, null, null, null, null, null, true, null, null, null, null, null, null, null, null, null, null, null, false, null, null));
            } else if (compJob) {
                String jid = "job-" + tc.id() + "-" + runTag;
                evs.add(ev(runTag + "-" + tc.id() + "-jr", LifecycleEventType.BACKGROUND_JOB_REGISTERED, t, tc.service(), opId, tc.operation(), null, null, jid, null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, true, null, null));
                evs.add(ev(runTag + "-" + tc.id() + "-ji", LifecycleEventType.BACKGROUND_JOB_INVALIDATED, t.plusMillis(10), tc.service(), opId, tc.operation(), null, null, jid, null, null, null, "ORDER_CANCELLED", false, null, null, null, null, null, null, null, null, null, null, null, true, null, null));
                evs.add(ev(runTag + "-" + tc.id() + "-js", LifecycleEventType.BACKGROUND_JOB_STARTED, t.plusMillis(20), tc.service(), opId, tc.operation(), null, null, jid, null, null, null, null, false, null, 0L, null, null, null, null, null, null, null, null, null, true, null, null));
                evs.add(ev(runTag + "-" + tc.id() + "-jc", LifecycleEventType.BACKGROUND_JOB_COMPLETED, t.plusMillis(90), tc.service(), opId, tc.operation(), null, null, jid, null, null, null, null, false, 70L, c, null, null, null, null, null, null, null, null, null, true, null, null));
            } else {
                evs.add(ev(runTag + "-" + tc.id() + "-cons", LifecycleEventType.RESULT_CONSUMED, t.plusMillis(20), tc.service(), opId, tc.operation(), "res-" + tc.id(), "caller", null, null, null, null, null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null));
            }
            evs.add(ev(runTag + "-" + tc.id() + "-end", LifecycleEventType.OPERATION_COMPLETED, t.plusMillis(mandatory ? 460 : 95), tc.service(), opId, tc.operation(), null, null, null, null, null, null, null, mandatory, mandatory ? 460L : 95L, c, null, null, null, null, null, null, null, null, null, compJob, null, null));
            ingest(syntheticScope, evs);
        }

        long detectionLatencyMs = System.currentTimeMillis() - wallStart;

        // Independent Ground-Truth Evaluation: inspect ONLY findings produced for this runTag
        List<FindingEntity> runFindings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(env.getOrganizationId(), env.getId(), PageRequest.of(0, 200))
                .stream()
                .filter(f -> (f.getOperationName() != null && f.getOperationName().contains(runTag))
                        || (f.getFingerprint() != null && f.getFingerprint().contains(runTag))
                        || (f.getTitle() != null && f.getTitle().contains(runTag)))
                .toList();

        Map<String, Set<String>> detectedRulesByService = runFindings.stream()
                .collect(Collectors.groupingBy(FindingEntity::getServiceName,
                        Collectors.mapping(FindingEntity::getRuleId, Collectors.toSet())));

        int tp = 0, fp = 0, fn = 0, tn = 0;
        List<Map<String, Object>> scenarioReport = new ArrayList<>();
        for (GroundTruthCase tc : cases) {
            Set<String> fired = detectedRulesByService.getOrDefault(tc.service(), Set.of());
            boolean expectPositive = tc.expectedRuleOrNull() != null;
            boolean actuallyDetected = expectPositive ? fired.contains(tc.expectedRuleOrNull()) : !fired.isEmpty();
            if (expectPositive && actuallyDetected) tp++;
            else if (expectPositive) fn++;
            else if (actuallyDetected) fp++;
            else tn++;
            scenarioReport.add(Map.of(
                    "scenarioId", tc.id(),
                    "service", tc.service(),
                    "expectedRule", tc.expectedRuleOrNull() != null ? tc.expectedRuleOrNull() : "NONE",
                    "detectedRules", fired,
                    "verdict", (expectPositive == actuallyDetected) ? "PASS" : "MISMATCH"
            ));
        }

        Double precision = (tp + fp) > 0 ? (double) tp / (tp + fp) : null;
        Double recall = (tp + fn) > 0 ? (double) tp / (tp + fn) : null;
        Double f1 = (precision != null && recall != null && (precision + recall) > 0)
                ? (2.0 * precision * recall) / (precision + recall) : null;
        Double fpr = (fp + tn) > 0 ? (double) fp / (fp + tn) : 0.0;

        BenchmarkExperimentEntity exp = new BenchmarkExperimentEntity();
        exp.setId(UUID.randomUUID().toString());
        exp.setOrganizationId(env.getOrganizationId());
        exp.setEnvironmentId(env.getId());
        exp.setName(expName);
        exp.setMode(mode);
        exp.setRandomSeed(seed);
        exp.setScenariosExecuted(cases.size());
        exp.setTruePositives(tp);
        exp.setFalsePositives(fp);
        exp.setFalseNegatives(fn);
        exp.setTrueNegatives(tn);
        exp.setPrecisionScore(precision);
        exp.setRecallScore(recall);
        exp.setF1Score(f1);
        exp.setFalsePositiveRate(fpr);
        exp.setTotalMeasuredCpuMs(totalCpuMs);
        exp.setAvoidableCpuMs(totalAvoidableCpuMs);
        exp.setDetectionLatencyMs(detectionLatencyMs);
        exp.setDetailsJson(objectMapper.writeValueAsString(scenarioReport));
        exp.setExecutedByEmail(user.email());
        exp.setCreatedAt(startedAt);
        benchmarkRepository.save(exp);

        auditService.record(env.getOrganizationId(), user.userId(), user.email(), "BENCHMARK_EXECUTED",
                "BENCHMARK_EXPERIMENT", exp.getId(), Map.of("mode", mode, "seed", seed, "tp", tp, "fp", fp, "fn", fn));
        return exp;
    }

    private void ingest(IngestionPrincipal scope, List<LifecycleEventV1> events) {
        ingestionService.ingestLifecycleBatch(scope, new LifecycleBatchV1("1.0", "ghostload-ecom-lab", "0.7.0", 0L, events));
    }

    private long burnCpu(int targetMs) {
        long start = System.currentTimeMillis();
        long deadline = start + targetMs;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] b = "ghostload-ecom-benchmark".getBytes(StandardCharsets.UTF_8);
            while (System.currentTimeMillis() < deadline) {
                b = md.digest(b);
            }
        } catch (Exception ignored) {}
        return Math.max(1L, System.currentTimeMillis() - start);
    }

    private LifecycleEventV1 ev(
            String id, LifecycleEventType type, Instant ts, String svc, String opId, String opName,
            String resId, String consId, String jobId, String msgId, String idemKey, String resourceId,
            String reason, Boolean mandatory, Long durMs, Long cpuMs,
            String equivKey, String dataVer, Integer retryAttempt, Long cacheTtl, Long cacheBytes,
            String queryFp, Integer rowsRet, Integer rowsUsed, Boolean writeOp, Boolean compJob,
            Integer expectedConsumers, Boolean discardedResult) {
        return new LifecycleEventV1("1.0", id, type, ts, svc, opId, opName, null, null, null,
                resId, consId, jobId, msgId, idemKey, resourceId, reason, mandatory, durMs, cpuMs, null, Map.of(),
                equivKey, dataVer, retryAttempt, cacheTtl, cacheBytes, queryFp, rowsRet, rowsUsed, writeOp, compJob,
                expectedConsumers, discardedResult);
    }
}
