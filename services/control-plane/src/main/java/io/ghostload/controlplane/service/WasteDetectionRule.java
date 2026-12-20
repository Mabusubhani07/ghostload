package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;

import java.util.List;
import java.util.Optional;

public interface WasteDetectionRule {

    String ruleId();
    String ruleVersion();
    String category();

    record DetectionMatch(
            String fingerprint,
            String title,
            String summary,
            FindingSeverity severity,
            FindingConfidence confidence,
            Long postCancelDurationMs,
            Long avoidableCpuMs,
            String alternativeExplanations,
            String suggestedRemediation,
            List<EvidenceItem> evidence
    ) {}

    record EvidenceItem(
            String evidenceType,
            String referenceId,
            String summary,
            String payloadJson,
            java.time.Instant observedAt
    ) {}

    Optional<DetectionMatch> evaluate(
            ComputationEntity computation,
            List<LifecycleEventEntity> lifecycleEvents,
            List<TelemetrySpanEntity> spans
    );
}
