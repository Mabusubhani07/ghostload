# Computation Lineage Specification (v1)

## 1. Purpose
Standard distributed tracing records *what executed and how long it took*, but cannot establish *whether the produced output was consumed or remained useful*. GHOSTLOAD's Computation Lineage Engine constructs a directed graph for every tracked computation, fusing OpenTelemetry spans with explicit application semantic lifecycle signals.

## 2. Graph Data Model

### Node Types
- `CLIENT_REQUEST`
- `API_REQUEST`
- `SERVICE_OPERATION`
- `DATABASE_QUERY`
- `CACHE_OPERATION`
- `BACKGROUND_JOB`
- `MESSAGE`
- `FILE_OPERATION`
- `EXTERNAL_API_CALL`
- `COMPUTATION`
- `GENERATED_RESULT`
- `RESULT_CONSUMER`
- `BUSINESS_OUTCOME`

### Relationship (Edge) Types
- `TRIGGERED`
- `CALLED`
- `PRODUCED`
- `CONSUMED`
- `DEPENDS_ON`
- `RETRIED`
- `CANCELLED`
- `INVALIDATED`
- `EXPIRED`
- `COMPLETED`
- `DISCARDED`
- `COMPENSATED`

## 3. Computation Lifecycle State Machine

A computation begins in `CREATED` / `RUNNING` and transitions deterministically based on correlated events:
- `CREATED` -> `SCHEDULED` | `RUNNING`
- `RUNNING` -> `COMPLETED` | `CANCELLED` | `INVALIDATED`
- `COMPLETED` -> `CONSUMED` | `PARTIALLY_CONSUMED` | `DISCARDED` | `EXPIRED` | `UNVERIFIED`
- `CANCELLED` -> (may still receive post-cancellation `COMPLETED` or `DISCARDED` events, which become primary evidence for post-cancel execution)

**Invariant**: Absence of a `CONSUMED` event alone NEVER transitions a computation to confirmed waste; without an explicit `DISCARDED`, `CANCELLED`+post-cancel execution, or verified consumer expiry within the observation window, the outcome remains `UNVERIFIED` / `UNKNOWN`.

## 4. Out-of-Order, Duplicate & Incomplete Event Handling
1. **Duplicate Events**: Deduplicated using `(organization_id, event_id)`.
2. **Out-of-Order Events**: Node state and computation summary fields (`started_at`, `cancelled_at`, `completed_at`, `consumed_at`, `discarded_at`, `post_cancel_duration_ms`) are merged monotonically from event timestamps rather than arrival order.
3. **Missing Spans**: If semantic lifecycle events arrive before or without OTLP spans, a placeholder `SERVICE_OPERATION` node is materialized and enriched retroactively when OTLP spans arrive with the matching `trace_id` / `operation_id`.
4. **Clock Skew**: Post-cancellation duration uses the same service's monotonic/event clock where available; cross-service timestamp skew is flagged in `telemetry_completeness` and lowers confidence when timestamps are ambiguous.
