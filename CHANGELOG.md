# Changelog

All notable changes to GHOSTLOAD are documented in this file.

## [1.0.0] - 2026-12-20

### Full 12-Rule Completion, Async Ingestion & Automated E2E Verification
- Added Flyway `V7__all_twelve_detection_rules.sql` and implemented the remaining 6 detection modules (`GL-RULE-007` Message Processing Waste, `GL-RULE-008` Unnecessary Service Call, `GL-RULE-009` Resource Overprovisioning, `GL-RULE-010` Stale Scheduled Task, `GL-RULE-011` Computation After Invalidation, `GL-RULE-012` Redundant Data Transfer) plus full recommendation mappings.
- Added bounded asynchronous ingestion pipeline (`AsyncTelemetryProcessor`, `/api/v1/telemetry/lifecycle/async`, `/api/v1/telemetry/stats`) measured at 11,694 events/sec async ingress acceptance locally.
- Added automatic port-conflict detection to `scripts/ghostload.ps1` and live E2E acceptance verifier `tests/end-to-end/verify_all.mjs`.
- Verified all 8 Java integration test suites, Python/Node.js SDK tests, 24 Next.js routes, and live 21-page acceptance run.

## [0.8.0] - 2026-12-20

### Phases 4–8 — Infrastructure Observability, Cost & Optimization, Enterprise Platform, Benchmarks & Hardening
- **Phase 4**: Added Flyway `V3`, lightweight Go monitoring agent (`agents/go-agent`), non-double-counting `ResourceAttributionEngine`, observed Infrastructure Map (`/topology`), Service Intelligence (`/services`), and Agent Management (`/agents`).
- **Phase 5**: Added Flyway `V4`, multi-currency (USD/INR/EUR) `CostIntelligenceEngine`, `RecommendationEngine`, and approval-gated reversible `OptimizationService` enforcing `OBSERVE` default mode (`/costs`, `/recommendations`, `/optimizations`).
- **Phase 6**: Added Flyway `V5`, Alerts (`/alerts`), real binary PDF 1.4 / CSV / JSON Reports (`/reports`), Organizations/RBAC/Operating Mode (`/organizations`), Settings (`/settings`), and Python, Node.js, and Go SDKs.
- **Phase 7**: Added Flyway `V6`, reproducible 11-service e-commerce BASELINE vs. OPTIMIZED Benchmark Laboratory with independent ground-truth Precision/Recall/F1 evaluator (`/benchmarks`), and k6 load test script.
- **Phase 8**: Added Kubernetes/Helm deployment manifests, Operational Runbook, Known Limitations, Deployment Guide, and measured Benchmark Report. Verified all 7 Java integration suites, Python & Node.js SDK tests, 24 compiled Next.js routes, and live 21-page acceptance run.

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
