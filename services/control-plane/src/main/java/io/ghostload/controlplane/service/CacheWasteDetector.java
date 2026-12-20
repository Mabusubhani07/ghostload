package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.CacheEntryEntity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.CacheEntryRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * GL-RULE-004 (v1.0.0): Cache Waste Detector.
 * Detects cached entries that expire or are evicted with zero accesses when fill cost or memory footprint is material.
 */
@Component
public class CacheWasteDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-004";
    public static final String RULE_VERSION = "1.0.0";
    private static final long MIN_FILL_COST_MS = 50L;
    private static final long MIN_SIZE_BYTES = 65_536L; // 64 KiB

    private final CacheEntryRepository cacheRepository;

    public CacheWasteDetector(CacheEntryRepository cacheRepository) {
        this.cacheRepository = cacheRepository;
    }

    @Override
    public String ruleId() { return RULE_ID; }

    @Override
    public String ruleVersion() { return RULE_VERSION; }

    @Override
    public String category() { return "CACHE_WASTE"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        List<CacheEntryEntity> entries = cacheRepository.findByComputationIdAndOrganizationId(
                comp.getId(), comp.getOrganizationId());

        for (CacheEntryEntity entry : entries) {
            if (!entry.isExpiredUnused() || entry.getExpiredAt() == null || entry.getAccessCount() > 0) {
                continue; // False-positive guard: accessed or not yet expired
            }
            if (entry.getFillCostMs() < MIN_FILL_COST_MS && entry.getSizeBytes() < MIN_SIZE_BYTES) {
                continue;
            }

            double sizeMb = entry.getSizeBytes() / (1024.0 * 1024.0);
            long byteSeconds = (entry.getSizeBytes() * Math.max(1L, entry.getTtlMs())) / 1000L;

            List<EvidenceItem> evidence = List.of(
                    new EvidenceItem(
                            "CACHE_INSERTED",
                            entry.getCacheKey(),
                            String.format("Cached '%s' (%.2f MB, TTL=%dms, fillCost=%dms)",
                                    entry.getCacheKey(), sizeMb, entry.getTtlMs(), entry.getFillCostMs()),
                            null,
                            entry.getInsertedAt()
                    ),
                    new EvidenceItem(
                            "CACHE_EXPIRED_UNUSED",
                            entry.getCacheKey() + ":expired",
                            "Cache entry expired (" + entry.getExpiryReason() + ") with 0 accesses (memory residency: "
                                    + byteSeconds + " byte-seconds)",
                            null,
                            entry.getExpiredAt()
                    )
            );

            FindingSeverity severity = (sizeMb >= 2.0 || entry.getFillCostMs() >= 200)
                    ? FindingSeverity.HIGH : FindingSeverity.MEDIUM;

            String title = String.format("Cached object '%s' (%.2f MB) expired with 0 accesses", entry.getCacheKey(), sizeMb);
            String summary = String.format(
                    "Service '%s' spent %dms computing and caching key '%s' (%.2f MB, TTL %dms), which expired (%s) without a single cache hit (%d byte-seconds consumed).",
                    entry.getServiceName(), entry.getFillCostMs(), entry.getCacheKey(), sizeMb,
                    entry.getTtlMs(), entry.getExpiryReason(), byteSeconds);

            String fingerprint = RULE_ID + ":" + entry.getServiceName() + ":" + normalizeKeyPrefix(entry.getCacheKey());
            return Optional.of(new DetectionMatch(
                    fingerprint, title, summary, severity, FindingConfidence.CONFIRMED,
                    entry.getFillCostMs(), entry.getFillCostMs(),
                    "Cache pre-warming may intentionally populate keys for disaster recovery or rare SLA-critical traffic spikes.",
                    "Switch eager cache population to lazy read-through caching, shorten TTL for low-reuse keys, or cache compact projections instead of full payloads.",
                    evidence
            ));
        }

        return Optional.empty();
    }

    private String normalizeKeyPrefix(String key) {
        int idx = key.indexOf(':');
        return idx > 0 ? key.substring(0, idx) : key;
    }
}
