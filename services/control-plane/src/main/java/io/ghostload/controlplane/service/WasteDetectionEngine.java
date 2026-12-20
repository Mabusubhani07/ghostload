package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.FindingEvidenceEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.FindingEvidenceRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.LifecycleEventRepository;
import io.ghostload.controlplane.repository.TelemetrySpanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class WasteDetectionEngine {

    private final List<WasteDetectionRule> rules;
    private final LifecycleEventRepository lifecycleEventRepository;
    private final TelemetrySpanRepository spanRepository;
    private final FindingRepository findingRepository;
    private final FindingEvidenceRepository evidenceRepository;

    public WasteDetectionEngine(List<WasteDetectionRule> rules,
                                LifecycleEventRepository lifecycleEventRepository,
                                TelemetrySpanRepository spanRepository,
                                FindingRepository findingRepository,
                                FindingEvidenceRepository evidenceRepository) {
        this.rules = rules;
        this.lifecycleEventRepository = lifecycleEventRepository;
        this.spanRepository = spanRepository;
        this.findingRepository = findingRepository;
        this.evidenceRepository = evidenceRepository;
    }

    @Transactional
    public void evaluate(ComputationEntity computation) {
        List<LifecycleEventEntity> events = lifecycleEventRepository
                .findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(computation.getId(), computation.getOrganizationId());
        List<TelemetrySpanEntity> spans = spanRepository
                .findByComputationIdAndOrganizationIdOrderByStartTimeAsc(computation.getId(), computation.getOrganizationId());

        for (WasteDetectionRule rule : rules) {
            Optional<WasteDetectionRule.DetectionMatch> matchOpt = rule.evaluate(computation, events, spans);
            if (matchOpt.isEmpty()) continue;

            WasteDetectionRule.DetectionMatch match = matchOpt.get();
            Instant now = Instant.now();

            FindingEntity finding = findingRepository
                    .findByEnvironmentIdAndFingerprint(computation.getEnvironmentId(), match.fingerprint())
                    .map(existing -> {
                        boolean newComputation = !existing.getComputationId().equals(computation.getId());
                        if (newComputation) {
                            existing.setOccurrenceCount(existing.getOccurrenceCount() + 1);
                            existing.setComputationId(computation.getId());
                            if (existing.getStatus() == FindingStatus.RESOLVED) {
                                existing.setStatus(FindingStatus.OPEN);
                                existing.setResolvedAt(null);
                            }
                        }
                        existing.setTitle(match.title());
                        existing.setSummary(match.summary());
                        existing.setSeverity(match.severity());
                        existing.setConfidence(match.confidence());
                        existing.setPostCancelDurationMs(match.postCancelDurationMs());
                        if (match.avoidableCpuMs() != null) {
                            existing.setAvoidableCpuMs(match.avoidableCpuMs());
                        }
                        existing.setTelemetryCompleteness(computation.getTelemetryCompleteness());
                        existing.setLastDetectedAt(now);
                        return existing;
                    })
                    .orElseGet(() -> {
                        FindingEntity f = new FindingEntity();
                        f.setId(UUID.randomUUID().toString());
                        f.setOrganizationId(computation.getOrganizationId());
                        f.setProjectId(computation.getProjectId());
                        f.setEnvironmentId(computation.getEnvironmentId());
                        f.setComputationId(computation.getId());
                        f.setFingerprint(match.fingerprint());
                        f.setRuleId(rule.ruleId());
                        f.setRuleVersion(rule.ruleVersion());
                        f.setCategory(rule.category());
                        f.setTitle(match.title());
                        f.setSummary(match.summary());
                        f.setServiceName(computation.getServiceName());
                        f.setOperationName(computation.getOperationName());
                        f.setSeverity(match.severity());
                        f.setConfidence(match.confidence());
                        f.setStatus(FindingStatus.OPEN);
                        f.setOccurrenceCount(1L);
                        f.setPostCancelDurationMs(match.postCancelDurationMs());
                        f.setAvoidableCpuMs(match.avoidableCpuMs());
                        f.setTelemetryCompleteness(computation.getTelemetryCompleteness());
                        f.setAlternativeExplanations(match.alternativeExplanations());
                        f.setSuggestedRemediation(match.suggestedRemediation());
                        f.setFirstDetectedAt(now);
                        f.setLastDetectedAt(now);
                        return f;
                    });

            finding = findingRepository.save(finding);

            for (WasteDetectionRule.EvidenceItem item : match.evidence()) {
                if (!evidenceRepository.existsByFindingIdAndEvidenceTypeAndReferenceId(
                        finding.getId(), item.evidenceType(), item.referenceId())) {
                    evidenceRepository.save(new FindingEvidenceEntity(
                            UUID.randomUUID().toString(),
                            computation.getOrganizationId(),
                            finding.getId(),
                            item.evidenceType(),
                            item.referenceId(),
                            item.summary(),
                            item.payloadJson(),
                            item.observedAt() != null ? item.observedAt() : now
                    ));
                }
            }
        }
    }
}
