# Computational Waste Detection Algorithms

## Rule Framework Contract
Every rule implements `WasteDetectionRule` with:
- `ruleId` & `ruleVersion`
- `requiredTelemetry`
- `configurableThresholds`
- `exclusionConditions`
- `observationWindowMs`
- `evidenceRequirements`
- `confidenceModel` (explicit categorical rubric, never fabricated probability percentages)
- `knownLimitations`

---

## GL-RULE-001: Abandoned Request Detector (`v1.0.0`)
- **Condition**: `cancelledAt != null && completedAt != null && postCancelDurationMs >= 150ms && !consumed`.
- **False-Positive Exclusions**: `mandatorySideEffect == true`, `outcomeAchieved == true`, `consumed == true`.
- **Confidence**: `CONFIRMED` with explicit `OPERATION_CANCELLED` + `RESULT_DISCARDED`; `HIGH_CONFIDENCE` with explicit `OPERATION_CANCELLED` only.

## GL-RULE-002: Duplicate Computation Detector (`v1.0.0`)
- **Condition**: `>= 3` equivalent executions sharing `(environmentId, serviceName, equivalenceKey, dataVersion)` within a `5000ms` window.
- **False-Positive Exclusions**: Missing `equivalenceKey`, `mandatorySideEffect == true`, or changed `dataVersion` (never assumes identical route names imply identical outcomes).
- **Confidence**: `CONFIRMED` when explicit `dataVersion` matches identically; `HIGH_CONFIDENCE` when `equivalenceKey` matches without `dataVersion`.

## GL-RULE-003: Orphan Background Job Detector (`v1.0.0`)
- **Condition**: Background job (`background_jobs`) executes (`BACKGROUND_JOB_STARTED` / `COMPLETED`) after `BACKGROUND_JOB_INVALIDATED` (`state == ORPHANED`).
- **False-Positive Exclusions**: Jobs marked `compensationOrAudit == true` (refunds, cleanup, audit logs) and jobs halted cleanly before execution (`state == INVALIDATED`).
- **Confidence**: `CONFIRMED` when both invalidation and post-invalidation execution events are correlated on `jobId`.

## GL-RULE-004: Cache Waste Detector (`v1.0.0`)
- **Condition**: `CACHE_EXPIRED` received with `accessCount == 0` AND (`fillCostMs >= 50ms` OR `sizeBytes >= 65536`).
- **False-Positive Exclusions**: Any entry with `accessCount > 0` or entries still live in cache without an explicit expiry/eviction signal.
- **Confidence**: `CONFIRMED`.

## GL-RULE-005: Database Result Waste Detector (`v1.0.0`)
- **Conditions**:
  1. Explicitly discarded read query (`resultDiscarded == true && executionTimeMs >= 50ms`) -> `CONFIRMED`
  2. N+1 query burst (`>= 10` executions of the same normalized `queryFingerprint` within one computation) -> `CONFIRMED`
  3. Severe over-fetching (`rowsReturned >= 500 && rowsUsed > 0 && rowsUsed / rowsReturned < 0.05`) -> `HIGH_CONFIDENCE`
- **False-Positive Exclusions**: `writeOperation == true` (`INSERT`/`UPDATE`/`DELETE`) and `mandatorySideEffect == true`.

## GL-RULE-006: Retry Waste Detector (`v1.0.0`)
- **Conditions**:
  1. Duplicate retry (`retryAttempt >= 1`) executing for an `idempotencyKey` that ALREADY achieved `consumed == true` or `outcomeAchieved == true` -> `CONFIRMED`
  2. Excessive retry amplification (`retryAttempt >= 3`) -> `HIGH_CONFIDENCE` (`CONFIRMED` at `>= 4`)
- **False-Positive Exclusions**: Legitimate transient recovery retries (`retryAttempt <= 2` with no prior succeeded execution on the same `idempotencyKey`).
