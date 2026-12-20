# GHOSTLOAD

> **See the computation nobody uses.**

GHOSTLOAD is an enterprise distributed observability and computational waste detection platform. Its primary engineering contribution is **Computation Lineage**: connecting execution telemetry with explicit semantic lifecycle signals to prove whether a computation's result was consumed, whether execution continued after its purpose disappeared, and how much avoidable infrastructure work occurred.

## Key Principles

- **Evidence-first**: Every finding attaches concrete trace spans, semantic lifecycle events, timestamps, rule version, confidence tier, and alternative explanations.
- **Zero fabricated metrics**: Unconnected environments render genuine empty states and onboarding workflows. Missing telemetry is surfaced explicitly as `unavailable`, `unknown`, or `unverified`.
- **Safe-by-default**: Defaults to `OBSERVE` mode. Critical transactions and required side effects are explicitly excluded from cancellation/waste classification.
- **Local-first & Distributed-ready**: Runs locally on Java 21 + Node.js 24 with zero paid cloud services (and ships a full pinned Docker Compose profile for PostgreSQL, ClickHouse, Redis, Kafka, OpenTelemetry Collector, Prometheus, and Grafana).

## Architecture Overview

```
Instrumented App (Java SDK + OTLP)
   │  X-Ghostload-Key: gl_live_...
   ▼
Telemetry Ingestion Plane (/api/v1/telemetry/otlp/v1/traces, /api/v1/telemetry/lifecycle)
   │  Idempotent deduplication + bounded async queue / Kafka topic
   ▼
Computation Lineage Engine  ──► Directed Computation Graph (Nodes, Edges, Lifecycle States)
   │
   ▼
Waste Detection Engine      ──► GL-RULE-001 (Abandoned Request Detector) + Evidence & Confidence
   │
   ▼
Control Plane API (/api/v1/*) ──► Enterprise Web Console (Next.js + React Flow + TanStack)
```

## Quick Start (Local Development Profile)

### Prerequisites
- Java 21 (`java -version`)
- Node.js 20+ / 24+ (`node -v`, `npm`)
- Optional (for distributed profile): Docker Desktop with Compose v2

### Windows (PowerShell)

```powershell
# 1. Check prerequisites and bootstrap Maven Wrapper (3.9.9)
.\scripts\ghostload.ps1 setup

# 2. Build all Java modules and the Next.js console
.\scripts\ghostload.ps1 build

# 3. Run unit, integration, tenant-isolation, and vertical-slice tests
.\scripts\ghostload.ps1 test

# 4. Start Control Plane (:8080), Sample Instrumented Java Lab (:8091), and Web Console (:3000)
.\scripts\ghostload.ps1 dev

# 5. Stop all running local services
.\scripts\ghostload.ps1 stop
```

### POSIX / Linux / macOS / WSL2

```bash
make setup
make build
make test
make dev
make stop
```

## First-Run Walkthrough

1. Open `http://localhost:3000` and register an account (first user becomes `ORGANIZATION_OWNER` for their newly created organization).
2. Create a **Project** and **Environment** (e.g., `workload-lab` / `local`), or use the **Integrations & Onboarding** workflow.
3. Generate a scoped **Ingestion API Key** (`gl_live_...`). Copy it once.
4. Connect the included instrumented Java workload app (`workload-lab/sample-java-app`) by configuring its ingestion key, or trigger a live test scenario from the lab endpoint:
   - `GET http://localhost:8091/api/reports/expensive?mode=inefficient&workMs=1200` (disconnect client at 150ms -> triggers `GL-RULE-001` **Confirmed** Abandoned Request finding)
   - `GET http://localhost:8091/api/reports/expensive?mode=optimized&workMs=1200` (disconnect client at 150ms -> propagates cancellation immediately, zero waste finding)
   - `POST http://localhost:8091/api/orders/critical-checkout` (disconnect client early -> marked `mandatory_side_effect=true`, excluded from waste findings to prevent false positives)
5. Inspect the finding in **Waste Intelligence**, click through to **Computation Explorer** to inspect the directed lineage graph, trace waterfall, cancellation marker, and raw evidence events.

## Repository Structure

```
ghostload/
├── apps/web-console/              # Next.js TypeScript enterprise UI console
├── services/control-plane/        # Java 21 Spring Boot modular backend
├── sdk/java/                      # GHOSTLOAD Java instrumentation SDK
├── packages/event-contracts/      # Versioned v1 event & lineage contracts + schemas
├── workload-lab/sample-java-app/  # Real instrumented Java app for vertical-slice validation
├── database/                      # PostgreSQL Flyway migrations & ClickHouse analytical DDL
├── infrastructure/                # Docker Compose, OTel Collector, Prometheus configs
├── docs/                          # PRD, HLD, LLD, Lineage Spec, Algorithms, ADRs, Threat Model
├── scripts/                       # PowerShell & POSIX developer automation
└── .github/workflows/             # CI build and verification pipeline
```

## Documentation

- [Project Status](PROJECT_STATUS.md)
- [Product Requirements Document](docs/architecture/PRD.md)
- [High-Level Design](docs/architecture/HLD.md)
- [Low-Level Design](docs/architecture/LLD.md)
- [Computation Lineage Specification](docs/algorithms/COMPUTATION_LINEAGE_SPEC.md)
- [Detection Algorithm Documentation](docs/algorithms/DETECTION_ALGORITHMS.md)
- [Security Threat Model](docs/security/THREAT_MODEL.md)
- [ADR-001: Modular Monolith to Extractable Services](docs/decisions/ADR-001-modular-monolith-to-services.md)
- [ADR-002: Storage Architecture & Local Profile](docs/decisions/ADR-002-storage-and-local-profile.md)
