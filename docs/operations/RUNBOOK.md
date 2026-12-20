# GHOSTLOAD Operational Runbook & Reliability Analysis

## 1. Failure Modes & Graceful Degradation
| Component Failure | Monitored App Impact | GHOSTLOAD Behavior | Recovery Procedure |
|---|---|---|---|
| Control Plane unavailable | **None** — SDKs use bounded non-blocking queues + 3s timeouts and shed load on overflow | SDKs increment `droppedEventsSinceLastBatch` and report telemetry gaps upon reconnection | Restart control plane; inspect `/api/v1/health` and `/actuator/health` |
| Duplicate / out-of-order events | None | Deduplicated via `(organization_id, event_id)` and `(environment_id, trace_id, span_id)`; timestamps merged monotonically under per-operation locking | Automatic convergence |
| Agent disconnection | None | Agent buffers up to `maxBuf` samples in memory, sheds oldest samples cleanly, and resumes on reconnect | Check `/agents` heartbeat column and `droppedTelemetryCount` |
| Accidental optimization action | Prevented by `OBSERVE` default mode, approval gate, cancellation-contract requirement, and `mandatorySideEffect` block | Action remains `PENDING_APPROVAL` until approved; live execution blocked outside `CONTROLLED_OPTIMIZATION` | Execute `POST /api/v1/optimizations/{id}/rollback` |

## 2. Database Backup, Restore & Retention
- **PostgreSQL Backup**: `pg_dump -Fc -h $POSTGRES_HOST -U $POSTGRES_USER $POSTGRES_DB > ghostload-backup.dump`
- **PostgreSQL Restore**: `pg_restore -h $POSTGRES_HOST -U $POSTGRES_USER -d $POSTGRES_DB --clean ghostload-backup.dump`
- **Local H2 Backup**: Copy `.ghostload-data/ghostload.mv.db` while control plane is stopped.
- **Retention Policy**: Configured per organization via `PUT /api/v1/settings` (`retentionDays`, default 30 days) and ClickHouse `TTL toDateTime(start_time) + INTERVAL 30 DAY`.
