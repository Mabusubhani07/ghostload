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

### Problem Statement
HTTP/gRPC requests often continue executing CPU-intensive loops, expensive database queries, or downstream RPCs long after the calling client has disconnected or timed out, because cancellation tokens are not propagated.

### Required Telemetry
- Operation start & completion timestamps (from OTLP span or `OPERATION_STARTED`/`OPERATION_COMPLETED`)
- Explicit cancellation signal (`OPERATION_CANCELLED` with `cancellationReason` such as `CLIENT_DISCONNECTED` or `REQUEST_TIMEOUT`)
- Optional stronger evidence: `RESULT_DISCARDED` event and measured `cpuTimeMs`

### Detection Condition
1. `cancelledAt != null` AND `completedAt != null`
2. `postCancelDurationMs = max(0, completedAt - cancelledAt)` exceeds `minPostCancelMs` (default: `150ms`)
3. `consumed == false` (no alternate consumer consumed the result)

### Exclusion Conditions (False-Positive Guards)
- `mandatorySideEffect == true` (e.g., payment capture, ledger commit, audit write, cleanup/compensation operation) -> **EXCLUDED**
- `outcomeAchieved == true` (explicit business outcome recorded despite client disconnect) -> **EXCLUDED**
- `alternateConsumerCount > 0` (shared/coalesced result consumed by another caller) -> **EXCLUDED**

### Evidence-Based Confidence Rubric
- **CONFIRMED**: Verified `OPERATION_CANCELLED` + verified post-cancel execution (`>= minPostCancelMs`) + explicit `RESULT_DISCARDED` (or confirmed zero consumers with non-side-effect declaration) + measured CPU or span duration after cancellation.
- **HIGH_CONFIDENCE**: Verified `OPERATION_CANCELLED` + verified post-cancel execution (`>= minPostCancelMs`), no `mandatorySideEffect` flag, no explicit `RESULT_DISCARDED` event yet observed.
- **SUSPECTED**: Inferred cancellation from OTLP span status/attributes without explicit semantic lifecycle event.
- **INSUFFICIENT_EVIDENCE**: Cancellation timestamp missing or clock order inconsistent (`completedAt < cancelledAt`).

### Known Limitations
- Cannot detect side effects that are not declared via `mandatorySideEffect=true` or `markOutcomeAchieved()`.
- Wall-clock post-cancellation duration is reported separately from measured thread CPU time (`cpuTimeMs`); wall-clock duration is never equated to CPU cost.
