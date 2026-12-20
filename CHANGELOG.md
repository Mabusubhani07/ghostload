# Changelog

All notable changes to GHOSTLOAD are documented in this file.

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
