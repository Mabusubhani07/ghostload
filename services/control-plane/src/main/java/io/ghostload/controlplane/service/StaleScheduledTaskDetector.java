package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-010 (v1.0.0): Stale Scheduled Task Detector.
 * Detects scheduled/cron workloads executing repeatedly (>=3 times) with zero downstream consumption or outcome.
 */
@Component
public class StaleScheduledTaskDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-010";
    public static final String RULE_VERSION = "1.0.0";
    private static final int MIN_STALE_RUNS = 3;

    private final ComputationRepository computationRepository;

    public StaleScheduledTaskDetector(ComputationRepository computationRepository) {
        this.computationRepository = computationRepository;
    }

    @Override public String ruleId() { return RULE_ID; }
    @Override public String ruleVersion() { return RULE_VERSION; }
    @Override public String category() { return "STALE_SCHEDULED_TASK"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        if (!comp.isScheduledTask() || comp.isMandatorySideEffect() || comp.isConsumed() || comp.isOutcomeAchieved()) {
            return Optional.empty();
        }
        if (comp.getCompletedAt() == null) return Optional.empty();

        List<ComputationEntity> runs = computationRepository
                .findByEnvironmentIdAndServiceNameAndOperationNameAndScheduledTaskTrueOrderByCreatedAtDesc(
                        comp.getEnvironmentId(), comp.getServiceName(), comp.getOperationName())
                .stream()
                .filter(c -> !c.isConsumed() && !c.isOutcomeAchieved() && !c.isMandatorySideEffect())
                .toList();

        if (runs.size() < MIN_STALE_RUNS) return Optional.empty();

        boolean anyExplicitDiscard = runs.stream().anyMatch(ComputationEntity::isDiscarded);
        long totalCpu = runs.stream().mapToLong(c -> c.getMeasuredCpuMs() != null ? c.getMeasuredCpuMs() : 0L).sum();

        List<EvidenceItem> evidence = runs.stream().limit(5)
                .map(r -> new EvidenceItem("STALE_SCHEDULED_RUN", r.getOperationId(),
                        "Scheduled run '" + r.getOperationName() + "' completed (" + r.getLifecycleState()
                                + ", CPU=" + (r.getMeasuredCpuMs() != null ? r.getMeasuredCpuMs() : 0) + "ms) with 0 consumers.",
                        null, r.getUpdatedAt()))
                .toList();

        return Optional.of(new DetectionMatch(
                RULE_ID + ":" + comp.getServiceName() + ":" + comp.getOperationName(),
                "Stale scheduled task '" + comp.getOperationName() + "' ran " + runs.size() + "x with zero consumption",
                "Recurring scheduled task '" + comp.getOperationName() + "' on '" + comp.getServiceName()
                        + "' executed " + runs.size() + " consecutive times without any downstream consumer or business outcome.",
                FindingSeverity.MEDIUM,
                anyExplicitDiscard ? FindingConfidence.CONFIRMED : FindingConfidence.HIGH_CONFIDENCE,
                comp.getDurationMs(),
                totalCpu > 0 ? Long.valueOf(totalCpu) : null,
                "Scheduled maintenance jobs that produce side effects without downstream readers should emit OUTCOME_ACHIEVED or set mandatorySideEffect=true.",
                "Audit cron/scheduler triggers, disable obsolete periodic exports, or switch to event-driven execution on actual demand.",
                evidence
        ));
    }
}
