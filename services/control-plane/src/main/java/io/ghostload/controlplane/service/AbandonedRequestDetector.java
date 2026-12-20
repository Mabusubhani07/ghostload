package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.controlplane.config.GhostloadProperties;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-001 (v1.0.0): Abandoned Request Detector.
 * Detects requests that continue executing computation after a verified client disconnect/cancellation
 * when no alternate consumer consumes the result and no mandatory side effect is declared.
 */
@Component
public class AbandonedRequestDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-001";
    public static final String RULE_VERSION = "1.0.0";

    private final long minPostCancelMs;

    public AbandonedRequestDetector(GhostloadProperties properties) {
        this.minPostCancelMs = properties.detection().abandonedMinPostCancelMs();
    }

    @Override
    public String ruleId() { return RULE_ID; }

    @Override
    public String ruleVersion() { return RULE_VERSION; }

    @Override
    public String category() { return "ABANDONED_REQUEST"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        // Mandatory exclusions to prevent false positives
        if (comp.isMandatorySideEffect() || comp.isOutcomeAchieved() || comp.isConsumed()) {
            return Optional.empty();
        }
        if (comp.getCancelledAt() == null || comp.getCompletedAt() == null) {
            return Optional.empty();
        }

        long postCancelMs = comp.getPostCancelDurationMs() != null ? comp.getPostCancelDurationMs() : 0L;
        if (postCancelMs < minPostCancelMs) {
            return Optional.empty();
        }

        boolean hasExplicitCancelEvent = lifecycleEvents.stream()
                .anyMatch(e -> e.getEventType() == LifecycleEventType.OPERATION_CANCELLED);
        boolean hasExplicitDiscardEvent = lifecycleEvents.stream()
                .anyMatch(e -> e.getEventType() == LifecycleEventType.RESULT_DISCARDED);

        FindingConfidence confidence;
        if (hasExplicitCancelEvent && hasExplicitDiscardEvent) {
            confidence = FindingConfidence.CONFIRMED;
        } else if (hasExplicitCancelEvent) {
            confidence = FindingConfidence.HIGH_CONFIDENCE;
        } else {
            confidence = FindingConfidence.SUSPECTED;
        }

        FindingSeverity severity;
        if (postCancelMs >= 1000) {
            severity = FindingSeverity.CRITICAL;
        } else if (postCancelMs >= 400) {
            severity = FindingSeverity.HIGH;
        } else {
            severity = FindingSeverity.MEDIUM;
        }

        List<EvidenceItem> evidence = new ArrayList<>();
        for (LifecycleEventEntity ev : lifecycleEvents) {
            if (ev.getEventType() == LifecycleEventType.OPERATION_CANCELLED
                    || ev.getEventType() == LifecycleEventType.RESULT_DISCARDED
                    || ev.getEventType() == LifecycleEventType.OPERATION_COMPLETED
                    || ev.getEventType() == LifecycleEventType.OPERATION_STARTED) {
                evidence.add(new EvidenceItem(
                        "LIFECYCLE_" + ev.getEventType().name(),
                        ev.getEventId(),
                        buildLifecycleSummary(ev),
                        ev.getAttributesJson(),
                        ev.getEventTimestamp()
                ));
            }
        }
        for (TelemetrySpanEntity span : spans) {
            if (span.getEndTime().isAfter(comp.getCancelledAt())) {
                evidence.add(new EvidenceItem(
                        "OTLP_SPAN_POST_CANCEL",
                        span.getTraceId() + ":" + span.getSpanId(),
                        "Span '" + span.getSpanName() + "' (" + span.getServiceName() + ") executed for "
                                + span.getDurationMs() + "ms and finished after cancellation at " + span.getEndTime(),
                        span.getAttributesJson(),
                        span.getEndTime()
                ));
            }
        }

        String reason = comp.getCancellationReason() != null ? comp.getCancellationReason() : "CLIENT_DISCONNECTED";
        String cpuNote = comp.getPostCancelCpuMs() != null
                ? " Measured post-cancel CPU time: " + comp.getPostCancelCpuMs() + "ms."
                : " Post-cancel thread CPU time unavailable (wall-clock duration reported separately).";

        String title = "Abandoned execution continued " + postCancelMs + "ms after " + reason + " in " + comp.getOperationName();
        String summary = "Operation '" + comp.getOperationName() + "' on service '" + comp.getServiceName()
                + "' received cancellation (" + reason + ") at " + comp.getCancelledAt()
                + " but continued executing until " + comp.getCompletedAt()
                + " (" + postCancelMs + "ms post-cancel wall-clock duration)."
                + (hasExplicitDiscardEvent ? " Produced result was explicitly marked DISCARDED." : "")
                + cpuNote;

        String fingerprint = RULE_ID + ":" + comp.getServiceName() + ":" + comp.getOperationName();

        return Optional.of(new DetectionMatch(
                fingerprint,
                title,
                summary,
                severity,
                confidence,
                postCancelMs,
                comp.getPostCancelCpuMs(),
                "Execution may be intentionally detached for side effects not yet declared via mandatorySideEffect=true, or a warm cache fill whose reuse occurs asynchronously.",
                "Propagate request cancellation tokens/Servlet AsyncContext disconnect listeners into compute loops and JDBC Statement.cancel() / query timeouts. Ensure read-only report endpoints abort promptly when client sockets close.",
                evidence
        ));
    }

    private String buildLifecycleSummary(LifecycleEventEntity ev) {
        return switch (ev.getEventType()) {
            case OPERATION_STARTED -> "Operation '" + ev.getOperationName() + "' started on " + ev.getServiceName();
            case OPERATION_CANCELLED -> "Cancellation signal (" + ev.getCancellationReason() + ") observed at " + ev.getEventTimestamp()
                    + (ev.getCpuTimeMs() != null ? " (cumulative CPU: " + ev.getCpuTimeMs() + "ms)" : "");
            case RESULT_DISCARDED -> "Generated result " + ev.getResultId() + " explicitly discarded (" + ev.getCancellationReason() + ")";
            case OPERATION_COMPLETED -> "Operation completed at " + ev.getEventTimestamp()
                    + (ev.getDurationMs() != null ? " (duration: " + ev.getDurationMs() + "ms" : "")
                    + (ev.getCpuTimeMs() != null ? ", cumulative CPU: " + ev.getCpuTimeMs() + "ms)" : (ev.getDurationMs() != null ? ")" : ""));
            default -> ev.getEventType().name();
        };
    }
}
