package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * GL-RULE-002 (v1.0.0): Duplicate Computation Detector.
 * Detects repeated equivalent read computations executing within a short time window
 * sharing both an explicit equivalenceKey and identical dataVersion.
 */
@Component
public class DuplicateComputationDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-002";
    public static final String RULE_VERSION = "1.0.0";
    private static final long WINDOW_MS = 5_000L;
    private static final int MIN_DUPLICATES = 3;

    private final ComputationRepository computationRepository;

    public DuplicateComputationDetector(ComputationRepository computationRepository) {
        this.computationRepository = computationRepository;
    }

    @Override
    public String ruleId() { return RULE_ID; }

    @Override
    public String ruleVersion() { return RULE_VERSION; }

    @Override
    public String category() { return "DUPLICATE_COMPUTATION"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        // Strict false-positive guards: never infer equivalence without an explicit key or on mandatory side effects
        if (comp.isMandatorySideEffect() || comp.getEquivalenceKey() == null || comp.getEquivalenceKey().isBlank()) {
            return Optional.empty();
        }
        if (comp.getCompletedAt() == null) {
            return Optional.empty();
        }

        Instant anchor = comp.getStartedAt() != null ? comp.getStartedAt() : comp.getCreatedAt();
        Instant windowStart = anchor.minusMillis(WINDOW_MS);

        List<ComputationEntity> candidates = computationRepository
                .findByEnvironmentIdAndServiceNameAndEquivalenceKeyAndStartedAtAfterOrderByStartedAtDesc(
                        comp.getEnvironmentId(), comp.getServiceName(), comp.getEquivalenceKey(), windowStart);

        // Filter strictly to computations with identical dataVersion (if dataVersion changed, recomputation is legitimate)
        List<ComputationEntity> equivalent = candidates.stream()
                .filter(c -> !c.isMandatorySideEffect())
                .filter(c -> Objects.equals(c.getDataVersion(), comp.getDataVersion()))
                .toList();

        if (equivalent.size() < MIN_DUPLICATES) {
            return Optional.empty();
        }

        int redundantCount = equivalent.size() - 1;
        long totalCpu = equivalent.stream().mapToLong(c -> c.getMeasuredCpuMs() != null ? c.getMeasuredCpuMs() : 0L).sum();
        long avgCpu = equivalent.isEmpty() ? 0L : totalCpu / equivalent.size();
        Long avoidableCpu = totalCpu > 0 ? Math.max(0L, totalCpu - avgCpu) : null;
        long totalWall = equivalent.stream().mapToLong(c -> c.getDurationMs() != null ? c.getDurationMs() : 0L).sum();
        long redundantWall = Math.max(0L, totalWall - (totalWall / equivalent.size()));

        boolean hasDataVersion = comp.getDataVersion() != null && !comp.getDataVersion().isBlank();
        FindingConfidence confidence = hasDataVersion ? FindingConfidence.CONFIRMED : FindingConfidence.HIGH_CONFIDENCE;
        FindingSeverity severity = equivalent.size() >= 5 || redundantWall >= 1000
                ? FindingSeverity.HIGH : FindingSeverity.MEDIUM;

        List<EvidenceItem> evidence = new ArrayList<>();
        for (ComputationEntity dup : equivalent.stream().limit(6).toList()) {
            evidence.add(new EvidenceItem(
                    "DUPLICATE_COMPUTATION_INSTANCE",
                    dup.getOperationId(),
                    "Equivalent execution '" + dup.getOperationName() + "' (equivalenceKey=" + dup.getEquivalenceKey()
                            + ", dataVersion=" + (dup.getDataVersion() != null ? dup.getDataVersion() : "unspecified")
                            + ") ran for " + (dup.getDurationMs() != null ? dup.getDurationMs() : 0) + "ms"
                            + (dup.getMeasuredCpuMs() != null ? " (CPU: " + dup.getMeasuredCpuMs() + "ms)" : ""),
                    null,
                    dup.getStartedAt() != null ? dup.getStartedAt() : dup.getCreatedAt()
            ));
        }

        String title = equivalent.size() + " equivalent executions of '" + comp.getOperationName() + "' within " + WINDOW_MS + "ms";
        String summary = "Service '" + comp.getServiceName() + "' executed " + equivalent.size()
                + " equivalent computations for equivalenceKey='" + comp.getEquivalenceKey() + "'"
                + (hasDataVersion ? " at identical dataVersion='" + comp.getDataVersion() + "'" : "")
                + " within a " + WINDOW_MS + "ms window (" + redundantCount + " potentially avoidable recomputations totaling ~"
                + redundantWall + "ms wall time).";

        String fingerprint = RULE_ID + ":" + comp.getServiceName() + ":" + comp.getEquivalenceKey();
        return Optional.of(new DetectionMatch(
                fingerprint, title, summary, severity, confidence, redundantWall, avoidableCpu,
                "Callers may require independent non-cached fresh reads if underlying data changed without updating dataVersion.",
                "Introduce single-flight request coalescing (deduplicating concurrent in-flight keys) or short-TTL read-through caching keyed by (equivalenceKey, dataVersion).",
                evidence
        ));
    }
}
