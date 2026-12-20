package io.ghostload.controlplane.service;

import io.ghostload.contracts.v1.FindingConfidence;
import io.ghostload.contracts.v1.FindingSeverity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.QueryExecutionEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.QueryExecutionRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * GL-RULE-005 (v1.0.0): Database Result Waste Detector.
 * Detects discarded expensive read queries, severe row over-fetching, and N+1 identical query bursts.
 * Strictly excludes write operations and mandatory side effects.
 */
@Component
public class DatabaseResultWasteDetector implements WasteDetectionRule {

    public static final String RULE_ID = "GL-RULE-005";
    public static final String RULE_VERSION = "1.0.0";
    private static final long MIN_DISCARDED_QUERY_MS = 50L;
    private static final int OVERFETCH_MIN_ROWS = 500;
    private static final double OVERFETCH_MAX_UTILIZATION = 0.05;
    private static final int N_PLUS_ONE_THRESHOLD = 10;

    private final QueryExecutionRepository queryRepository;

    public DatabaseResultWasteDetector(QueryExecutionRepository queryRepository) {
        this.queryRepository = queryRepository;
    }

    @Override
    public String ruleId() { return RULE_ID; }

    @Override
    public String ruleVersion() { return RULE_VERSION; }

    @Override
    public String category() { return "DATABASE_RESULT_WASTE"; }

    @Override
    public Optional<DetectionMatch> evaluate(ComputationEntity comp,
                                             List<LifecycleEventEntity> lifecycleEvents,
                                             List<TelemetrySpanEntity> spans) {
        if (comp.isMandatorySideEffect()) {
            return Optional.empty();
        }
        List<QueryExecutionEntity> queries = queryRepository
                .findByComputationIdAndOrganizationIdOrderByExecutedAtAsc(comp.getId(), comp.getOrganizationId())
                .stream()
                .filter(q -> !q.isWriteOperation()) // False-positive guard: never flag required writes
                .toList();

        if (queries.isEmpty()) {
            return Optional.empty();
        }

        // 1. Explicitly discarded expensive read queries
        for (QueryExecutionEntity q : queries) {
            if (q.isResultDiscarded() && q.getExecutionTimeMs() >= MIN_DISCARDED_QUERY_MS) {
                List<EvidenceItem> evidence = List.of(new EvidenceItem(
                        "DISCARDED_DB_QUERY",
                        q.getId(),
                        "Read query '" + q.getQueryFingerprint() + "' ran for " + q.getExecutionTimeMs()
                                + "ms returning " + q.getRowsReturned() + " rows, then result was explicitly discarded.",
                        null,
                        q.getExecutedAt()
                ));
                String fingerprint = RULE_ID + ":DISCARDED:" + comp.getServiceName() + ":" + Math.abs(q.getQueryFingerprint().hashCode());
                return Optional.of(new DetectionMatch(
                        fingerprint,
                        "Expensive database query (" + q.getExecutionTimeMs() + "ms) discarded in " + comp.getOperationName(),
                        "Service '" + comp.getServiceName() + "' executed read query '" + q.getQueryFingerprint()
                                + "' (" + q.getExecutionTimeMs() + "ms, " + q.getRowsReturned() + " rows) whose result set was explicitly discarded.",
                        q.getExecutionTimeMs() >= 300 ? FindingSeverity.HIGH : FindingSeverity.MEDIUM,
                        FindingConfidence.CONFIRMED,
                        q.getExecutionTimeMs(),
                        null,
                        "Query may have been executed speculatively in parallel branches; verify if cancellation or lazy evaluation can defer execution.",
                        "Defer query execution until preconditions pass, propagate JDBC Statement.cancel(), or avoid fetching unused query branches.",
                        evidence
                ));
            }
        }

        // 2. N+1 repeated identical normalized query inside a single computation
        Map<String, List<QueryExecutionEntity>> byFp = queries.stream()
                .collect(Collectors.groupingBy(QueryExecutionEntity::getQueryFingerprint));
        for (Map.Entry<String, List<QueryExecutionEntity>> entry : byFp.entrySet()) {
            List<QueryExecutionEntity> group = entry.getValue();
            if (group.size() >= N_PLUS_ONE_THRESHOLD) {
                long totalMs = group.stream().mapToLong(QueryExecutionEntity::getExecutionTimeMs).sum();
                List<EvidenceItem> evidence = new ArrayList<>();
                evidence.add(new EvidenceItem(
                        "N_PLUS_ONE_QUERY_BURST",
                        comp.getOperationId() + ":nplus1",
                        "Normalized query '" + entry.getKey() + "' executed " + group.size()
                                + " times within operation '" + comp.getOperationName() + "' (total DB time: " + totalMs + "ms).",
                        null,
                        group.get(group.size() - 1).getExecutedAt()
                ));
                String fingerprint = RULE_ID + ":NPLUS1:" + comp.getServiceName() + ":" + Math.abs(entry.getKey().hashCode());
                return Optional.of(new DetectionMatch(
                        fingerprint,
                        "N+1 query pattern (" + group.size() + " executions) in " + comp.getOperationName(),
                        "Operation '" + comp.getOperationName() + "' executed identical normalized query '" + entry.getKey()
                                + "' " + group.size() + " times (" + totalMs + "ms total execution time).",
                        totalMs >= 200 || group.size() >= 20 ? FindingSeverity.HIGH : FindingSeverity.MEDIUM,
                        FindingConfidence.CONFIRMED,
                        totalMs,
                        null,
                        "Batching may be constrained if each iteration depends dynamically on external non-SQL state.",
                        "Replace per-item loop queries with a single batched IN (...) query or JOIN FETCH / DataLoader pattern.",
                        evidence
                ));
            }
        }

        // 3. Severe over-fetching (<5% row utilization on >=500 returned rows)
        for (QueryExecutionEntity q : queries) {
            if (q.getRowsReturned() >= OVERFETCH_MIN_ROWS && q.getRowsUsed() > 0) {
                double utilization = (double) q.getRowsUsed() / (double) q.getRowsReturned();
                if (utilization < OVERFETCH_MAX_UTILIZATION) {
                    List<EvidenceItem> evidence = List.of(new EvidenceItem(
                            "OVERFETCHED_DB_QUERY",
                            q.getId(),
                            String.format("Query '%s' returned %d rows in %dms, but only %d rows (%.2f%%) were used.",
                                    q.getQueryFingerprint(), q.getRowsReturned(), q.getExecutionTimeMs(),
                                    q.getRowsUsed(), utilization * 100.0),
                            null,
                            q.getExecutedAt()
                    ));
                    String fingerprint = RULE_ID + ":OVERFETCH:" + comp.getServiceName() + ":" + Math.abs(q.getQueryFingerprint().hashCode());
                    return Optional.of(new DetectionMatch(
                            fingerprint,
                            String.format("Severe query over-fetching (%d/%d rows used) in %s",
                                    q.getRowsUsed(), q.getRowsReturned(), comp.getOperationName()),
                            String.format("Query '%s' fetched %d rows (%dms) while application code consumed only %d rows (%.2f%% utilization).",
                                    q.getQueryFingerprint(), q.getRowsReturned(), q.getExecutionTimeMs(),
                                    q.getRowsUsed(), utilization * 100.0),
                            FindingSeverity.MEDIUM,
                            FindingConfidence.HIGH_CONFIDENCE,
                            q.getExecutionTimeMs(),
                            null,
                            "In-memory filtering or counting may require inspecting additional rows if predicates cannot be pushed down.",
                            "Push pagination (LIMIT/OFFSET or keyset cursor) and filter predicates directly into SQL.",
                            evidence
                    ));
                }
            }
        }

        return Optional.empty();
    }
}
