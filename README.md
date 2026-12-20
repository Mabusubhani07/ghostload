# GHOSTLOAD

> **See the computation nobody uses.**

GHOSTLOAD is an enterprise **Distributed Computational Waste Detection, Infrastructure Intelligence, and Cloud Cost Optimization** platform.

Traditional observability tools answer *what ran*, *how long it took*, and *whether it errored*. GHOSTLOAD goes one layer deeper through **Computation Lineage** — correlating OpenTelemetry execution traces with explicit semantic lifecycle signals to prove **whether a computation's result was actually consumed, whether execution continued after its purpose disappeared, and how much avoidable infrastructure work occurred**.

---

## Core Engineering Capabilities

- **Computation Lineage Engine**: Models every traced operation as a directed graph (`CLIENT_REQUEST`, `SERVICE_OPERATION`, `DATABASE_QUERY`, `CACHE_OPERATION`, `BACKGROUND_JOB`, `MESSAGE`, `GENERATED_RESULT`, `RESULT_CONSUMER`, `BUSINESS_OUTCOME`) across synchronous and asynchronous boundaries, with idempotent deduplication, out-of-order convergence, multi-consumer tracking (`PARTIALLY_CONSUMED` → `CONSUMED`), and ancestor/downstream impact traversal.
- **12/12 Evidence-Backed Waste Detection Rules**: Every detection attaches concrete supporting telemetry, rule version, explicit false-positive exclusions, categorical confidence (`CONFIRMED`, `HIGH_CONFIDENCE`, `SUSPECTED`, `INSUFFICIENT_EVIDENCE`), known alternative explanations, and actionable remediation steps.
- **Non-Double-Counting Resource Attribution**: Separates directly measured thread CPU (`ThreadMXBean` / `process.cpuUsage`) and host/agent counters from wall-clock duration, subtracting child span overlap so parent and child operations are never double-counted.
- **Transparent Multi-Currency Cost Intelligence (`USD` / `INR` / `EUR`)**: Explicitly separates measured resource quantities, estimated expenditure, and reclaimability-adjusted potential savings — never claiming cloud bill savings from raw CPU drops without reclaimability assumptions.
- **Safe-by-Default Controlled Optimization**: Defaults to `OBSERVE` mode. Staging dry runs, explicit RBAC approval, application-defined cancellation-contract verification, mandatory side-effect blocks, audit logging, and one-click rollbacks are enforced at the API layer.
- **Zero Fabricated Metrics**: Unconnected environments render genuine empty states with guided onboarding; missing signals are surfaced explicitly as `unavailable`, `unknown`, or `unverified`.
- **Multi-Tenant Enterprise Security**: BCrypt + HS256 JWT authentication, 7 enterprise RBAC roles (`ORGANIZATION_OWNER` to `READ_ONLY_VIEWER`), tenant-isolated queries, SHA-256+pepper hashed ingestion keys (`gl_live_...`), automatic sensitive attribute redaction (`[REDACTED]`), and immutable audit logs.
- **21-Page Dark-First Enterprise Console**: Built with Next.js 15, React 19, TypeScript strict mode, Tailwind CSS 4, TanStack Query, and React Flow (plus light-theme toggle and `Ctrl+K` command palette).

---

## System Architecture

```mermaid
flowchart LR
    subgraph Apps["Monitored Applications & Workload Lab"]
        SDK["Java / Python / Node.js / Go SDKs\n(OTLP + Semantic Lifecycle)"]
        Agent["Go Monitoring Agent\n(Host / Container Counters)"]
    end

    subgraph Ingestion["Telemetry Ingestion Plane"]
        OTLP["/api/v1/telemetry/otlp/v1/traces"]
        LC["/api/v1/telemetry/lifecycle\n/api/v1/telemetry/lifecycle/async"]
        AG["/api/v1/telemetry/agents/heartbeat\n/api/v1/telemetry/resources"]
    end

    subgraph Intelligence["Computational Intelligence Plane"]
        Lineage["Computation Lineage Engine\n(Directed Graph + Async Correlation)"]
        Rules["Waste Detection Engine\n(GL-RULE-001 through GL-RULE-012)"]
        Cost["Resource Attribution &\nCost Intelligence Engine"]
        Opt["Recommendation &\nOptimization Controller"]
    end

    subgraph Storage["Storage Plane"]
        PG["PostgreSQL (Flyway V1-V7)\nLocal Profile: H2 PostgreSQL Mode"]
        CH["ClickHouse Analytics\n(Distributed Profile)"]
    end

    subgraph Console["Visualization Plane"]
        UI["Enterprise Web Console\n(Next.js 15 + React Flow — 21 Pages)"]
    end

    SDK -->|"X-Ghostload-Key"| OTLP
    SDK -->|"X-Ghostload-Key"| LC
    Agent -->|"X-Ghostload-Key"| AG
    OTLP --> Lineage
    LC --> Lineage
    AG --> Cost
    Lineage --> Rules
    Lineage --> PG
    Rules --> PG
    Rules --> Cost
    Rules --> Opt
    Cost --> PG
    Opt --> PG
    PG --> UI
    CH -.->|"Distributed Profile"| UI
```

---

## All 12 Built-In Waste Detection Modules

| Rule ID | Detector | What It Detects | Built-In False-Positive Guards |
|---|---|---|---|
| `GL-RULE-001` | **Abandoned Request** | Execution continuing `>= 150ms` after verified client disconnect/cancellation | Excludes `mandatorySideEffect=true`, `outcomeAchieved=true`, `consumed=true` |
| `GL-RULE-002` | **Duplicate Computation** | `>= 3` equivalent executions sharing `(equivalenceKey, dataVersion)` within `5s` | Excludes changing `dataVersion`, missing `equivalenceKey`, `mandatorySideEffect=true` |
| `GL-RULE-003` | **Orphan Background Job** | Background job executing after parent operation/job was invalidated | Excludes `compensationOrAudit=true` (refunds, cleanup, audit) and halted jobs |
| `GL-RULE-004` | **Cache Waste** | Cached object expiring with `0` accesses despite material size or fill cost | Excludes entries with `accessCount > 0` or still-active entries without expiry |
| `GL-RULE-005` | **Database Result Waste** | Discarded read queries (`>= 50ms`), N+1 bursts (`>= 10` identical queries), or `< 5%` row utilization on `>= 500` rows | Strictly excludes SQL write queries (`writeOperation=true`) and mandatory side effects |
| `GL-RULE-006` | **Retry Waste** | Post-success duplicate retries on same `idempotencyKey`, or `>= 3` retry attempts | Excludes legitimate transient recovery retries (`attempt <= 2` without prior success) |
| `GL-RULE-007` | **Message Processing Waste** | Duplicate consumer deliveries (`>= 2x`) on the same `messageId` | Distinct consumer groups use group-scoped message IDs |
| `GL-RULE-008` | **Unnecessary Service Call** | Non-DB downstream RPC/dependency calls whose parent output was discarded | Excludes `mandatorySideEffect=true`, `consumed=true`, DB spans, and client-cancelled ops |
| `GL-RULE-009` | **Resource Overprovisioning** | Registered hosts/containers with `>= 2` cores under 15% CPU or 20% memory limit | Retains 35% rightsizing headroom margin; flags peak-demand caveats |
| `GL-RULE-010` | **Stale Scheduled Task** | Recurring scheduled jobs running `>= 3` times with zero consumption or outcome | Excludes tasks declaring `OUTCOME_ACHIEVED` or `mandatorySideEffect=true` |
| `GL-RULE-011` | **Computation After Invalidation** | Execution continuing `>= 100ms` after explicit `INPUT_INVALIDATED` | Excludes `mandatorySideEffect=true` and consumed outcomes |
| `GL-RULE-012` | **Redundant Data Transfer** | Oversized payloads (`>= 1 MiB`) explicitly discarded or `< 10%` field utilization | Excludes payloads `< 1 MiB` and mandatory side effects |

---

## Enterprise Console Pages (All 21 Connected to Live APIs)

| Section | Pages |
|---|---|
| **Observability & Lineage** | Platform Overview (`/`), Live Operations (`/operations`), Infrastructure Map (`/topology`), Computation Explorer & Lineage Graph (`/computations`, `/computations/[id]`), Service Intelligence (`/services`) |
| **Waste & Workload Analytics** | Waste Intelligence & Evidence Triage (`/findings`, `/findings/[id]`), Database Intelligence (`/database`), Cache Intelligence (`/cache`), Background Jobs (`/jobs`) |
| **FinOps & Remediation** | Cost Intelligence (`/costs`), Recommendations (`/recommendations`), Optimization Center (`/optimizations`) |
| **Testing & Reporting** | Benchmark Laboratory (`/benchmarks`), Live Workload Lab (`/lab`), Downloadable PDF/CSV/JSON Reports (`/reports`), Alerts (`/alerts`) |
| **Governance & Platform** | Integrations & Scoped Credentials (`/integrations`), Agent Management (`/agents`), Organizations & RBAC (`/organizations`), Audit Logs (`/audit`), Platform Settings (`/settings`) |

---

## Quick Start (Zero-Docker Local Profile)

### Prerequisites
- **Java 21** (`java -version`)
- **Node.js 20+ / 24+** (`node -v`, `npm`)
- Optional: **Python 3** (for Python SDK tests), **Docker Desktop** (for distributed infrastructure profile), **Go 1.23+** (to compile `agents/go-agent` natively)

### Windows (PowerShell)

```powershell
# 1. Verify prerequisites, bootstrap pinned Maven 3.9.9, and install web dependencies
.\scripts\ghostload.ps1 setup

# 2. Build all 5 Java modules and the Next.js production web console
.\scripts\ghostload.ps1 build

# 3. Run all Java unit/integration suites, Python SDK tests, Node.js SDK tests, and TypeScript checks
.\scripts\ghostload.ps1 test

# 4. Start Control Plane (:8080), Sample Java Workload Lab (:8091), and Web Console (:3000 or auto-fallback :3005)
.\scripts\ghostload.ps1 dev

# 5. (Optional) Populate the isolated live Workload Laboratory Demo with real telemetry across all 12 rules
powershell -ExecutionPolicy Bypass -File .\scripts\seed-demo-lab.ps1

# 6. Stop all running local services
.\scripts\ghostload.ps1 stop
```

### Linux / macOS / WSL2

```bash
make setup
make build
make test
make dev
```

### Live Demo Walkthrough
After starting GHOSTLOAD and running `scripts/seed-demo-lab.ps1`, open the Web Console (`http://localhost:3000` or `http://localhost:3005` if `3000` is occupied) and click **"Launch Live Workload Lab Demo (Real Telemetry)"** (or sign in as `demo@ghostload.local` / `GhostloadDemo!2026`).
- Select **`ecommerce-workload-lab`** (badged `WORKLOAD LAB`) to explore 12 active services, all 12/12 detection rules with clickable evidence, interactive React Flow lineage graphs, OTLP waterfalls, observed topology, USD/INR cost attribution, recommendations, dry-run optimizations, alerts, benchmarks, and PDF/CSV/JSON report exports.
- Switch to **`production-external`** in the top environment selector to see the genuine empty state and onboarding workflow when no external telemetry is connected.

---

## Distributed Infrastructure & Kubernetes Deployment

```bash
cp .env.example .env
# Edit .env with strong non-default secrets
docker compose up -d
SPRING_PROFILES_ACTIVE=distributed java -jar services/control-plane/target/ghostload-control-plane-0.2.0.jar
```

Kubernetes and Helm deployment manifests live in [infrastructure/kubernetes/](infrastructure/kubernetes/) and [infrastructure/helm/ghostload/](infrastructure/helm/ghostload/). See [docs/deployment/DEPLOYMENT_GUIDE.md](docs/deployment/DEPLOYMENT_GUIDE.md) for full instructions.

---

## Verified Test & Benchmark Results

Measured on a Windows 11 workstation (12 cores, 15.67 GB RAM, JDK 21.0.9, Node 24.18.0, `local` profile). Full methodology and honest bottleneck disclosures are recorded in [docs/benchmarks/BENCHMARK_REPORT.md](docs/benchmarks/BENCHMARK_REPORT.md):

| Check / Metric | Measured Result |
|---|---|
| Java Maven Reactor (`mvn -B test package`) | **5/5 modules built, 12/12 tests passing** (all 8 integration suites) |
| Go Monitoring Agent & Go SDK (`go test ./...`) | **100% passing & native binary compiled** (`go1.23.4`, live heartbeat & resource flush verified) |
| Python & Node.js SDK Unit Tests | **100% passing** (`unittest` + `node --test`) |
| Next.js TypeScript & Production Build | **0 TS errors**, **24/24 routes compiled**, **21/21 console pages HTTP 200** |
| 11-Service E-Commerce Ground-Truth Benchmark (seed `42`) | **Precision = 100%**, **Recall = 100%**, **F1 = 1.00**, **FPR = 0.0%**, **Detection Latency = 2,372 ms** |
| Common API Latency (`/api/v1/overview`, `n=30`) | **p50 = 14.91 ms**, **p95 = 24.24 ms** (target `< 300 ms`) |
| Async Ingress Acceptance (`/api/v1/telemetry/lifecycle/async`) | **11,694 events/sec** (2,000 events in 171 ms); sync local H2 storage drain measured at 90.5 events/sec |

---

## Repository Structure

```text
ghostload/
├── apps/web-console/              # Next.js 15 TypeScript enterprise UI console (21 pages)
├── services/control-plane/        # Java 21 Spring Boot modular core (Flyway V1-V7, 12 rules, APIs)
├── agents/go-agent/               # Lightweight least-privilege Go host/container monitoring agent
├── sdk/
│   ├── java/                      # Non-blocking Java 21 SDK (ThreadMXBean CPU + OTLP spans)
│   ├── python/                    # Python 3 semantic lifecycle SDK + unittest suite
│   ├── nodejs/                    # Node.js ESM semantic lifecycle SDK + node:test suite
│   └── go/                        # Go semantic lifecycle SDK + go test suite
├── packages/event-contracts/      # Versioned v1 event & lineage DTOs + JSON Schema
├── workload-lab/
│   ├── sample-java-app/           # Real instrumented Spring Boot service (:8091, TCP RST triggers)
│   └── load-tests/                # k6 ingestion load test script
├── database/                      # PostgreSQL Flyway migrations (V1-V7) & ClickHouse analytical DDL
├── infrastructure/                # Docker Compose, Kubernetes, Helm, OTel Collector, Prometheus
├── tests/end-to-end/              # Automated live E2E acceptance & throughput verifier
├── scripts/                       # Windows PowerShell dev automation & live demo lab seeder
└── docs/                          # PRD, HLD, LLD, Lineage Spec, Algorithms, Threat Model, ADRs, Runbook, Benchmarks
```

---

## Documentation Index

- [Project Status](PROJECT_STATUS.md) · [Changelog](CHANGELOG.md) · [Roadmap](ROADMAP.md) · [Security Policy](SECURITY.md)
- [Product Requirements (PRD)](docs/architecture/PRD.md) · [High-Level Design (HLD)](docs/architecture/HLD.md) · [Low-Level Design (LLD)](docs/architecture/LLD.md)
- [Computation Lineage Specification](docs/algorithms/COMPUTATION_LINEAGE_SPEC.md) · [All 12 Detection Algorithms](docs/algorithms/DETECTION_ALGORITHMS.md)
- [Security Threat Model](docs/security/THREAT_MODEL.md) · [Operational Runbook](docs/operations/RUNBOOK.md) · [Known Limitations](docs/operations/KNOWN_LIMITATIONS.md)
- [Deployment Guide](docs/deployment/DEPLOYMENT_GUIDE.md) · [Performance Benchmark Report](docs/benchmarks/BENCHMARK_REPORT.md)
- [ADR-001: Modular Monolith to Services](docs/decisions/ADR-001-modular-monolith-to-services.md) · [ADR-002: Storage & Local Profile](docs/decisions/ADR-002-storage-and-local-profile.md)

## License

Apache License 2.0 — see [LICENSE](LICENSE).
