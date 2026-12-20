package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-011 (v1.0.0): Computation After Invalidation Detector.
 * Detects tasks whose input assumptions became invalid mid-execution (INPUT_INVALIDATED) yet continued running.
 */
@Component
public class ComputationAfterInvalidationDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-011";
    public static final String RULE_VERSION = "1.0.0";
    private static final long MIN_POST_INVALIDATION_MS = 100L;

    @Override public String ruleId() { return RULE_ID; }
    @Override public String ruleVersion() { return RULE_VERSION; }
    @Override public String category() { return "COMPUTATION_AFTER_INVALIDATION"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        if (comp.isMandatorySideEffect() || comp.isConsumed() || comp.getInvalidatedAt() == null || comp.getCompletedAt() == null) {
            return Optional.empty();
        }
        long postInvMs = Duration.between(comp.getInvalidatedAt(), comp.getCompletedAt()).toMillis();
        if (postInvMs < MIN_POST_INVALIDATION_MS) return Optional.empty();

        List<EvidenceItem> evidence = List.of(
                new EvidenceItem("INPUT_INVALIDATED", comp.getOperationId() + ":inv",
                        "Inputs for '" + comp.getOperationName() + "' were invalidated at " + comp.getInvalidatedAt()
                                + " (" + comp.getCancellationReason() + ")", null, comp.getInvalidatedAt()),
                new EvidenceItem("COMPLETED_AFTER_INVALIDATION", comp.getOperationId() + ":done",
                        "Operation continued for " + postInvMs + "ms after input invalidation until " + comp.getCompletedAt(),
                        null, comp.getCompletedAt())
        );

        return Optional.of(new DetectionMatch(
                RULE_ID + ":" + comp.getServiceName() + ":" + comp.getOperationName(),
                "Computation continued " + postInvMs + "ms after input invalidation in " + comp.getOperationName(),
                "Operation '" + comp.getOperationName() + "' on '" + comp.getServiceName()
                        + "' had its input assumptions invalidated at " + comp.getInvalidatedAt()
                        + " yet executed for another " + postInvMs + "ms.",
                postInvMs >= 500 ? FindingSeverity.HIGH : FindingSeverity.MEDIUM,
                FindingConfidence.CONFIRMED,
                postInvMs,
                comp.getMeasuredCpuMs(),
                "Snapshot-isolated reads may intentionally finish computing against an older consistent version.",
                "Check version/epoch tokens periodically inside long-running loops and abort stale recomputations immediately.",
                evidence
        ));
    }
}
