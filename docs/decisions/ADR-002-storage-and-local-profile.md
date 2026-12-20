# ADR-002: Dual Storage & Profile Strategy (Local vs. Distributed)

## Status
Accepted (Phase 1)

## Problem
GHOSTLOAD's production architecture uses PostgreSQL, ClickHouse, Redis, and Apache Kafka. However, developers and CI environments may lack Docker Desktop or full distributed infrastructure while developing and verifying functional correctness.

## Requirements
- Full distributed infrastructure profile with pinned container images (`docker-compose.yml`).
- Lightweight local development profile requiring only Java 21 and Node.js.
- Identical Flyway SQL migrations and JPA repositories across both profiles—zero fake/mock storage backends.

## Selected Approach
- **Distributed Profile (`distributed`)**: PostgreSQL 16 (Flyway managed) + ClickHouse 24 (analytical DDL in `database/clickhouse/`) + Redis 7 + Kafka KRaft 3.8 + OTel Collector.
- **Local Profile (`local`)**: File-backed H2 configured in `MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE` executing the exact same Flyway SQL migrations (`V1__initial_schema.sql`), paired with an in-process bounded async `TelemetryEventBus`.

## Trade-offs & Failure Modes
- H2 PostgreSQL mode does not support PostgreSQL-specific extensions (e.g., `pg_cron`) or ClickHouse MergeTree partitioning; migrations therefore stick to clean ANSI/PostgreSQL-standard DDL in `V1`, while ClickHouse partitioning DDL lives separately in `database/clickhouse/001_analytics_schema.sql`.
- Performance benchmarks must always disclose the active storage profile and never extrapolate H2 throughput to production PostgreSQL/ClickHouse clusters.
