# Changelog

All notable changes to GHOSTLOAD are documented in this file.

## [0.3.0-phase3] - 2026-12-20

### Phase 3 — Computation Intelligence
- Added Flyway migration `V2__phase3_computation_intelligence.sql` introducing `computation_results`, `background_jobs`, `cache_entries`, `query_executions`, and async correlation indexes.
- Extended `LifecycleEventV1` and `ghostload-sdk-java` with multi-consumer results, async messages, background job lifecycles, cache residency, database queries, equivalence keys, and retry tracking.
- Upgraded `ComputationLineageEngine` with multi-consumer consumption tracking, async producer-to-consumer message/job correlation, and `GET /api/v1/computations/{id}/impact`.
- Implemented five additional waste detection rules with strict false-positive guards: `GL-RULE-002` (Duplicate Computation), `GL-RULE-003` (Orphan Background Job), `GL-RULE-004` (Cache Waste), `GL-RULE-005` (Database Result Waste), and `GL-RULE-006` (Retry Waste).
- Added `/api/v1/intelligence/{database,cache,jobs}` endpoints and connected Database Intelligence (`/database`), Cache Intelligence (`/cache`), and Background Jobs (`/jobs`) pages in the web console.
- Expanded `workload-lab/sample-java-app` to 11 reproducible scenarios (6 waste patterns + 5 false-positive controls) and verified 100% precision and 0 false positives in both automated tests and live multi-JVM execution.

## [0.2.0-phase2] - 2026-12-20

### Phase 1 — Architecture & Foundation
- Established multi-module monorepo (`packages/event-contracts`, `sdk/java`, `services/control-plane`, `apps/web-console`, `workload-lab/sample-java-app`, `infrastructure/`, `database/`, `docs/`).
- Authored PRD, HLD, LLD, Computation Lineage Specification, Detection Algorithm Specification, Security Threat Model, and ADRs.
- Designed versioned `v1` event contracts and normalized PostgreSQL Flyway migrations (`V1__initial_schema.sql`) plus ClickHouse analytical DDL.
- Configured Docker Compose distributed infrastructure profile (PostgreSQL, ClickHouse, Redis, Kafka KRaft, OTel Collector, Prometheus, Grafana) and zero-Docker local development profile.
- Added GitHub Actions CI workflow and Windows PowerShell (`scripts/ghostload.ps1`) + `Makefile` developer tooling.
- Implemented JWT authentication, RBAC roles, multi-tenant organizations/projects/environments, scoped ingestion credentials, and audit logging.
- Built enterprise dark-first Next.js web console with the GHOSTLOAD design system.

### Phase 2 — First Working Vertical Slice
- Implemented `ghostload-sdk-java` with bounded async batching, load shedding, lifecycle event emission, and OTLP trace span correlation.
- Implemented OTLP HTTP/JSON (`/api/v1/telemetry/otlp/v1/traces`) and GHOSTLOAD semantic lifecycle (`/api/v1/telemetry/lifecycle`) ingestion endpoints with credential scoping and event deduplication.
- Built the Computation Lineage Engine (directed graph construction, lifecycle state machine, out-of-order & duplicate event handling, ancestor/downstream traversal).
- Implemented Waste Detection Rule `GL-RULE-001` (Abandoned Request Detector v1.0) with post-cancellation execution measurement, mandatory side-effect exclusion, confidence classification (`CONFIRMED` / `HIGH_CONFIDENCE` / `SUSPECTED` / `INSUFFICIENT_EVIDENCE`), and evidence attachment.
- Built real instrumented Java workload laboratory service (`catalog-query-service`) with reproducible inefficient, optimized, and critical-checkout (false-positive control) endpoints.
- Connected Overview, Live Operations, Computation Explorer (with interactive lineage graph & waterfall), Waste Intelligence (with evidence drill-down & triage workflow), Integrations/Onboarding, Organizations, and Audit Logs in the web console.
