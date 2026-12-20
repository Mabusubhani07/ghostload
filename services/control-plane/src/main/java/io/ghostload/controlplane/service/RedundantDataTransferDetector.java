package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-012 (v1.0.0): Redundant Data Transfer Detector.
 * Detects oversized payloads (>= 1 MiB) that are explicitly discarded or have <10% reported field utilization.
 */
@Component
public class RedundantDataTransferDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-012";
    public static final String RULE_VERSION = "1.0.0";
    private static final long MIN_BYTES = 1_048_576L; // 1 MiB

    @Override public String ruleId() { return RULE_ID; }
    @Override public String ruleVersion() { return RULE_VERSION; }
    @Override public String category() { return "REDUNDANT_DATA_TRANSFER"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        if (comp.isMandatorySideEffect() || comp.getAllocatedBytes() == null || comp.getAllocatedBytes() < MIN_BYTES) {
            return Optional.empty();
        }
        boolean lowFieldUtil = lifecycleEvents.stream()
                .anyMatch(e -> e.getAttributesJson() != null && e.getAttributesJson().contains("\"payload.utilization\":\"0.0"));
        if (!comp.isDiscarded() && !lowFieldUtil) {
            return Optional.empty();
        }

        double mb = comp.getAllocatedBytes() / (1024.0 * 1024.0);
        List<EvidenceItem> evidence = List.of(new EvidenceItem(
                "OVERSIZED_REDUNDANT_PAYLOAD",
                comp.getOperationId(),
                String.format("Operation '%s' generated/transferred %.2f MiB payload (%s).",
                        comp.getOperationName(), mb, comp.isDiscarded() ? "explicitly discarded" : "<10% payload field utilization"),
                null,
                comp.getUpdatedAt()
        ));

        return Optional.of(new DetectionMatch(
                RULE_ID + ":" + comp.getServiceName() + ":" + comp.getOperationName(),
                String.format("Redundant %.2f MiB data transfer in %s", mb, comp.getOperationName()),
                String.format("Service '%s' generated a %.2f MiB response payload in '%s' that was %s.",
                        comp.getServiceName(), mb, comp.getOperationName(),
                        comp.isDiscarded() ? "discarded before delivery" : "under 10% utilized by the consumer"),
                mb >= 5.0 ? FindingSeverity.HIGH : FindingSeverity.MEDIUM,
                FindingConfidence.CONFIRMED,
                comp.getDurationMs(),
                comp.getMeasuredCpuMs(),
                "Bulk export or archival endpoints legitimately serialize large payloads when explicitly requested.",
                "Adopt sparse fieldsets/projections, cursor pagination, ETag conditional requests, and response compression.",
                evidence
        ));
    }
}
