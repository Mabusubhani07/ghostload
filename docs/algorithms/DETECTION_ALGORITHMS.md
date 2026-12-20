# Computational Waste Detection Algorithms (All 12 Modules)

Every rule implements `WasteDetectionRule` with versioned metadata, configurable thresholds, explicit exclusion conditions, categorical evidence-based confidence (`CONFIRMED`, `HIGH_CONFIDENCE`, `SUSPECTED`, `INSUFFICIENT_EVIDENCE`), and documented limitations.

| Rule ID | Name | Detection Condition | False-Positive Exclusions |
|---|---|---|---|
| `GL-RULE-001` | Abandoned Request Detector | Post-cancellation execution `>= 150ms` with no consumption | `mandatorySideEffect=true`, `outcomeAchieved=true`, `consumed=true` |
| `GL-RULE-002` | Duplicate Computation Detector | `>= 3` equivalent executions sharing `(equivalenceKey, dataVersion)` within `5000ms` | Missing `equivalenceKey`, changing `dataVersion`, `mandatorySideEffect=true` |
| `GL-RULE-003` | Orphan Background Job Detector | Job executes (`STARTED`/`COMPLETED`) after `BACKGROUND_JOB_INVALIDATED` | `compensationOrAudit=true`, jobs halted cleanly before starting |
| `GL-RULE-004` | Cache Waste Detector | `CACHE_EXPIRED` with `0` accesses and `fillCostMs >= 50` or `sizeBytes >= 64 KiB` | Any entry with `accessCount > 0` or still live without expiry event |
| `GL-RULE-005` | Database Result Waste Detector | Discarded read query (`>= 50ms`), N+1 burst (`>= 10` identical fingerprints), or over-fetch (`< 5%` rows used on `>= 500` rows) | `writeOperation=true`, `mandatorySideEffect=true` |
| `GL-RULE-006` | Retry Waste Detector | Post-success duplicate retry on same `idempotencyKey`, or `retryAttempt >= 3` | Single transient recovery retries (`retryAttempt <= 2` without prior success) |
| `GL-RULE-007` | Message Processing Waste Detector | Same `messageId` consumed `>= 2` times by the same service | Distinct consumer groups using group-scoped IDs |
| `GL-RULE-008` | Unnecessary Service Call Detector | Non-DB downstream `DEPENDENCY_REGISTERED` / `CLIENT` spans whose parent output was explicitly discarded | `mandatorySideEffect=true`, `consumed=true`, client-cancelled ops owned by `GL-RULE-001`, DB spans |
| `GL-RULE-009` | Resource Overprovisioning Detector | Registered agent with `>= 2` cores and CPU `< 15%` or memory `< 20%` of limit (recommends rightsizing with 35% headroom margin) | Hosts/containers without configured limits or `< 2` cores |
| `GL-RULE-010` | Stale Scheduled Task Detector | Scheduled task (`scheduled.task=true`) executing `>= 3` times with zero consumption or outcome | `mandatorySideEffect=true`, `outcomeAchieved=true`, `consumed=true` |
| `GL-RULE-011` | Computation After Invalidation Detector | Execution continuing `>= 100ms` after explicit `INPUT_INVALIDATED` | `mandatorySideEffect=true`, `consumed=true` |
| `GL-RULE-012` | Redundant Data Transfer Detector | Payload `>= 1 MiB` explicitly discarded or `< 10%` reported field utilization | `mandatorySideEffect=true` or payloads `< 1 MiB` |
