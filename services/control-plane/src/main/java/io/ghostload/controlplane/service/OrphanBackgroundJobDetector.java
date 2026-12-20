package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.BackgroundJobEntity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.BackgroundJobRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-003 (v1.0.0): Orphan Background Job Detector.
 * Detects background tasks that execute after their originating operation or job was invalidated.
 * Excludes compensation, cleanup, and audit jobs explicitly.
 */
@Component
public class OrphanBackgroundJobDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-003";
    public static final String RULE_VERSION = "1.0.0";

    private final BackgroundJobRepository jobRepository;

    public OrphanBackgroundJobDetector(BackgroundJobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Override
    public String ruleId() { return RULE_ID; }

    @Override
    public String ruleVersion() { return RULE_VERSION; }

    @Override
    public String category() { return "ORPHAN_BACKGROUND_JOB"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        List<BackgroundJobEntity> linkedJobs = jobRepository
                .findByOriginComputationIdOrExecutionComputationId(comp.getId(), comp.getId());

        for (BackgroundJobEntity job : linkedJobs) {
            if (job.isCompensationOrAudit()) {
                continue; // False-positive guard: compensation, refund, cleanup, and audit jobs must run
            }
            if (!"ORPHANED".equals(job.getState()) || job.getInvalidatedAt() == null) {
                continue;
            }
            if (job.getStartedAt() == null && job.getCompletedAt() == null) {
                continue; // Job was invalidated cleanly before executing
            }

            List<EvidenceItem> evidence = new ArrayList<>();
            evidence.add(new EvidenceItem(
                    "JOB_INVALIDATED",
                    job.getJobId(),
                    "Background job '" + job.getJobName() + "' (jobId=" + job.getJobId()
                            + ") was invalidated at " + job.getInvalidatedAt()
                            + " (reason: " + job.getInvalidationReason() + ")",
                    null,
                    job.getInvalidatedAt()
            ));
            Instant execTs = job.getCompletedAt() != null ? job.getCompletedAt() : job.getStartedAt();
            evidence.add(new EvidenceItem(
                    "JOB_EXECUTED_AFTER_INVALIDATION",
                    job.getJobId() + ":exec",
                    "Job '" + job.getJobName() + "' executed despite invalidation (duration: "
                            + (job.getDurationMs() != null ? job.getDurationMs() : 0) + "ms"
                            + (job.getCpuTimeMs() != null ? ", CPU: " + job.getCpuTimeMs() + "ms" : "") + ")",
                    null,
                    execTs
            ));

            long durationMs = job.getDurationMs() != null ? job.getDurationMs() : 0L;
            FindingSeverity severity = durationMs >= 500 ? FindingSeverity.HIGH : FindingSeverity.MEDIUM;
            String title = "Orphan background job '" + job.getJobName() + "' executed after " + job.getInvalidationReason();
            String summary = "Background job '" + job.getJobName() + "' (jobId=" + job.getJobId()
                    + ") on service '" + job.getServiceName() + "' was invalidated at " + job.getInvalidatedAt()
                    + " (" + job.getInvalidationReason() + ") but still executed"
                    + (durationMs > 0 ? " for " + durationMs + "ms" : "") + ".";

            String fingerprint = RULE_ID + ":" + job.getServiceName() + ":" + job.getJobName();
            return Optional.of(new DetectionMatch(
                    fingerprint, title, summary, severity, FindingConfidence.CONFIRMED,
                    durationMs, job.getCpuTimeMs(),
                    "If this job performs mandatory cleanup, refund, or audit recording after cancellation, mark it with compensationOrAudit=true.",
                    "Check originating entity status (e.g. order status / cancellation flag) before executing queued jobs, and remove or dead-letter invalidated queue messages.",
                    evidence
            ));
        }

        return Optional.empty();
    }
}
