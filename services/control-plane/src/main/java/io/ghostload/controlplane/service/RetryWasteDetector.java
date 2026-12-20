package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-006 (v1.0.0): Retry Waste Detector.
 * Detects excessive retry amplification (>=3 attempts) or duplicate retries after a prior attempt
 * with the same idempotencyKey already succeeded.
 */
@Component
public class RetryWasteDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-006";
    public static final String RULE_VERSION = "1.0.0";
    private static final int MAX_BENIGN_RETRY_ATTEMPT = 2;

    private final ComputationRepository computationRepository;

    public RetryWasteDetector(ComputationRepository computationRepository) {
        this.computationRepository = computationRepository;
    }

    @Override
    public String ruleId() { return RULE_ID; }

    @Override
    public String ruleVersion() { return RULE_VERSION; }

    @Override
    public String category() { return "RETRY_WASTE"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        List<ComputationEntity> sameIdem = (comp.getIdempotencyKey() != null && !comp.getIdempotencyKey().isBlank())
                ? computationRepository.findByEnvironmentIdAndIdempotencyKeyOrderByStartedAtAsc(
                        comp.getEnvironmentId(), comp.getIdempotencyKey())
                : List.of();

        long priorSuccessCount = sameIdem.stream()
                .filter(c -> !c.getId().equals(comp.getId()))
                .filter(c -> c.isConsumed() || c.isOutcomeAchieved())
                .count();

        boolean duplicatePostSuccess = priorSuccessCount > 0 && comp.getRetryAttempt() >= 1;
        boolean excessiveRetries = comp.getRetryAttempt() > MAX_BENIGN_RETRY_ATTEMPT;

        if (!duplicatePostSuccess && !excessiveRetries) {
            return Optional.empty(); // Legitimate single transient recovery retry is excluded
        }

        List<EvidenceItem> evidence = new ArrayList<>();
        evidence.add(new EvidenceItem(
                duplicatePostSuccess ? "POST_SUCCESS_DUPLICATE_RETRY" : "EXCESSIVE_RETRY_ATTEMPT",
                comp.getOperationId(),
                "Operation '" + comp.getOperationName() + "' executed retry attempt #" + comp.getRetryAttempt()
                        + (comp.getIdempotencyKey() != null ? " (idempotencyKey=" + comp.getIdempotencyKey() + ")" : "")
                        + (duplicatePostSuccess ? " AFTER a prior attempt already succeeded." : "."),
                null,
                comp.getUpdatedAt()
        ));

        for (ComputationEntity prior : sameIdem) {
            if (!prior.getId().equals(comp.getId())) {
                evidence.add(new EvidenceItem(
                        "PRIOR_IDEMPOTENT_EXECUTION",
                        prior.getOperationId(),
                        "Sibling execution (attempt #" + prior.getRetryAttempt() + ", state=" + prior.getLifecycleState()
                                + ", outcomeAchieved=" + prior.isOutcomeAchieved() + ")",
                        null,
                        prior.getStartedAt() != null ? prior.getStartedAt() : prior.getCreatedAt()
                ));
            }
        }

        FindingConfidence confidence = (duplicatePostSuccess || comp.getRetryAttempt() >= 4)
                ? FindingConfidence.CONFIRMED : FindingConfidence.HIGH_CONFIDENCE;
        FindingSeverity severity = duplicatePostSuccess || comp.getRetryAttempt() >= 4
                ? FindingSeverity.HIGH : FindingSeverity.MEDIUM;

        String title = duplicatePostSuccess
                ? "Duplicate retry executed after prior success in " + comp.getOperationName()
                : "Excessive retry amplification (attempt #" + comp.getRetryAttempt() + ") in " + comp.getOperationName();
        String summary = duplicatePostSuccess
                ? "Service '" + comp.getServiceName() + "' executed retry attempt #" + comp.getRetryAttempt()
                  + " for idempotencyKey='" + comp.getIdempotencyKey() + "' despite an earlier execution already succeeding."
                : "Service '" + comp.getServiceName() + "' performed " + comp.getRetryAttempt()
                  + " retry attempts on '" + comp.getOperationName() + "', amplifying downstream load.";

        String fingerprint = RULE_ID + ":" + comp.getServiceName() + ":" + comp.getOperationName();
        return Optional.of(new DetectionMatch(
                fingerprint, title, summary, severity, confidence,
                comp.getDurationMs(), comp.getMeasuredCpuMs(),
                "Transient upstream network partitions can legitimately require bounded retries with backoff.",
                "Enforce idempotency-key short-circuiting on receivers, cap retry budgets (<=2 retries), add exponential backoff with jitter, and open circuit breakers on persistent downstream failures.",
                evidence
        ));
    }
}
