package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-007 (v1.0.0): Message Processing Waste Detector.
 * Detects duplicate consumer processing of the same messageId across computations.
 */
@Component
public class MessageProcessingWasteDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-007";
    public static final String RULE_VERSION = "1.0.0";

    private final ComputationRepository computationRepository;

    public MessageProcessingWasteDetector(ComputationRepository computationRepository) {
        this.computationRepository = computationRepository;
    }

    @Override public String ruleId() { return RULE_ID; }
    @Override public String ruleVersion() { return RULE_VERSION; }
    @Override public String category() { return "MESSAGE_PROCESSING_WASTE"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        if (comp.getMessageId() == null || comp.getMessageId().isBlank()) return Optional.empty();
        boolean isConsumer = lifecycleEvents.stream()
                .anyMatch(e -> e.getEventType() == LifecycleEventType.MESSAGE_CONSUMED);
        if (!isConsumer) return Optional.empty();

        List<ComputationEntity> sameMsg = computationRepository
                .findByEnvironmentIdAndMessageIdOrderByCreatedAtAsc(comp.getEnvironmentId(), comp.getMessageId());
        // Count consumer executions on the same service sharing this messageId
        List<ComputationEntity> consumerExecs = sameMsg.stream()
                .filter(c -> c.getServiceName().equals(comp.getServiceName()))
                .toList();
        if (consumerExecs.size() < 2) return Optional.empty();

        long redundantCpu = consumerExecs.stream().skip(1)
                .mapToLong(c -> c.getMeasuredCpuMs() != null ? c.getMeasuredCpuMs() : 0L).sum();

        List<EvidenceItem> evidence = consumerExecs.stream()
                .map(c -> new EvidenceItem("DUPLICATE_MESSAGE_CONSUMER", c.getOperationId(),
                        "Service '" + c.getServiceName() + "' processed messageId='" + comp.getMessageId()
                                + "' in operation '" + c.getOperationName() + "'", null, c.getUpdatedAt()))
                .toList();

        return Optional.of(new DetectionMatch(
                RULE_ID + ":" + comp.getServiceName() + ":" + comp.getMessageId(),
                "Duplicate message processing (" + consumerExecs.size() + "x) for message " + comp.getMessageId(),
                "Service '" + comp.getServiceName() + "' processed messageId='" + comp.getMessageId() + "' "
                        + consumerExecs.size() + " times (" + (consumerExecs.size() - 1) + " redundant deliveries).",
                consumerExecs.size() >= 3 ? FindingSeverity.HIGH : FindingSeverity.MEDIUM,
                FindingConfidence.CONFIRMED,
                comp.getDurationMs(),
                redundantCpu > 0 ? Long.valueOf(redundantCpu) : comp.getMeasuredCpuMs(),
                "At-least-once brokers may redeliver messages after consumer rebalance unless deduplicated.",
                "Implement an idempotent consumer inbox table keyed by (consumerGroup, messageId) before executing business logic.",
                evidence
        ));
    }
}
