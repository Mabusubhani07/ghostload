package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-008 (v1.0.0): Unnecessary Service Call Detector.
 * Detects downstream external/service calls whose parent output was explicitly discarded without mandatory side effects.
 */
@Component
public class UnnecessaryServiceCallDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-008";
    public static final String RULE_VERSION = "1.0.0";

    @Override public String ruleId() { return RULE_ID; }
    @Override public String ruleVersion() { return RULE_VERSION; }
    @Override public String category() { return "UNNECESSARY_SERVICE_CALL"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        if (comp.isMandatorySideEffect() || comp.isConsumed() || comp.isOutcomeAchieved()
                || !comp.isDiscarded() || comp.getCancelledAt() != null) {
            return Optional.empty();
        }
        List<LifecycleEventEntity> depEvents = lifecycleEvents.stream()
                .filter(e -> e.getEventType() == LifecycleEventType.DEPENDENCY_REGISTERED).toList();
        List<TelemetrySpanEntity> clientSpans = spans.stream()
                .filter(s -> "CLIENT".equalsIgnoreCase(s.getSpanKind()))
                .filter(s -> s.getAttributesJson() == null || !s.getAttributesJson().toLowerCase().contains("db.system"))
                .toList();

        if (depEvents.isEmpty() && clientSpans.isEmpty()) return Optional.empty();

        List<EvidenceItem> evidence = new ArrayList<>();
        for (LifecycleEventEntity d : depEvents) {
            evidence.add(new EvidenceItem("DISCARDED_DOWNSTREAM_CALL", d.getEventId(),
                    "Downstream dependency invoked by '" + comp.getOperationName() + "' (event=" + d.getEventId() + ") whose output was discarded.",
                    d.getAttributesJson(), d.getEventTimestamp()));
        }
        long clientWall = 0L;
        for (TelemetrySpanEntity s : clientSpans) {
            clientWall += s.getDurationMs();
            evidence.add(new EvidenceItem("DISCARDED_CLIENT_SPAN", s.getSpanId(),
                    "Downstream CLIENT span '" + s.getSpanName() + "' (" + s.getDurationMs() + "ms) discarded.",
                    s.getAttributesJson(), s.getEndTime()));
        }

        int totalCalls = depEvents.size() + clientSpans.size();
        return Optional.of(new DetectionMatch(
                RULE_ID + ":" + comp.getServiceName() + ":" + comp.getOperationName(),
                totalCalls + " downstream service call(s) discarded in " + comp.getOperationName(),
                "Operation '" + comp.getOperationName() + "' invoked " + totalCalls
                        + " downstream service call(s) whose combined output was explicitly discarded.",
                totalCalls >= 3 || clientWall >= 300 ? FindingSeverity.HIGH : FindingSeverity.MEDIUM,
                FindingConfidence.CONFIRMED,
                clientWall > 0 ? Long.valueOf(clientWall) : comp.getDurationMs(),
                comp.getMeasuredCpuMs(),
                "Speculative parallel fan-out may intentionally race replicas for tail-latency hedging.",
                "Defer downstream RPC calls until caller preconditions pass, cancel in-flight fan-out branches on discard, and eliminate unused enrichments.",
                evidence
        ));
    }
}
