# GHOSTLOAD

**See the computation nobody uses.**

GHOSTLOAD is an open-source distributed observability and computational waste detection platform. Instead of stopping at CPU spikes and trace latency, it correlates OpenTelemetry traces with explicit semantic lifecycle events (**Computation Lineage**) to determine whether work was actually consumed, continued after client disconnect or invalidation, or ran redundantly.

## Architecture

```mermaid
flowchart LR
    Apps["Apps & SDKs\n(Java / Go / Python / Node.js)"] -->|OTLP + Lifecycle| Ingest["Ingestion API\n(/api/v1/telemetry/*)"]
    Agent["Go Agent\n(Host / Container)"] -->|Heartbeats + Counters| Ingest
    Ingest --> Core["Lineage Engine\n12 Waste Detectors\nAttribution & Cost"]
    Core --> DB["PostgreSQL (Flyway V1-V7)\nLocal: H2 PG Mode · Dist: + ClickHouse"]
    DB --> UI["Web Console\n(Next.js 15 · 21 Pages)"]
```

## Core Modules

- **Computation Lineage Engine**: Directed graph correlating traces, spans, async jobs, messages, and multi-consumer results with idempotent deduplication and ancestor/downstream impact traversal.
- **12 Waste Detection Rules (`GL-RULE-001`–`GL-RULE-012`)**: Abandoned requests, duplicate computation, orphan background jobs, unused cache expirations, discarded/N+1/over-fetched DB queries, retry amplification, duplicate message processing, unnecessary service calls, host overprovisioning, stale scheduled tasks, post-invalidation execution, and redundant large transfers. See [docs/algorithms/DETECTION_ALGORITHMS.md](docs/algorithms/DETECTION_ALGORITHMS.md).
- **Resource Attribution & Cost (`USD` / `INR` / `EUR`)**: Separates measured thread CPU from wall-clock time, subtracts child span overlap to prevent double-counting, and separates measured cost from reclaimability-adjusted savings.
- **Controlled Optimization**: Defaults to `OBSERVE` mode. Mutations require dry runs, RBAC approval, application cancellation contracts, audit logs, and rollback support.
- **Multi-Tenant Security**: BCrypt + HS256 JWT, 7 RBAC roles, tenant-scoped queries, SHA-256+pepper ingestion keys (`gl_live_...`), and automatic secret redaction.
- **Zero Fabricated Metrics**: Unconnected environments render genuine empty states; missing signals report `unavailable`, `unknown`, or `unverified`.
- **21-Page Web Console**: Overview, Live Operations, Infrastructure Map, Computation Explorer, Findings, Services, Database, Cache, Background Jobs, Costs, Recommendations, Optimizations, Benchmarks, Workload Lab, Reports (PDF/CSV/JSON), Alerts, Integrations, Agents, Organizations, Audit Logs, and Settings.

## Quick Start (Local, No Docker Required)

Requires **Java 21** and **Node.js 20+**. Optional: **Go 1.23+**, **Python 3**, **Docker**.

### Windows (PowerShell)

```powershell
.\scripts\ghostload.ps1 setup    # checks tools, bootstraps Maven 3.9.9, installs web deps
.\scripts\ghostload.ps1 build    # builds all 5 Java modules + Next.js console
.\scripts\ghostload.ps1 test     # runs Java, Python, Node.js, Go, and TypeScript suites
.\scripts\ghostload.ps1 dev      # starts API (:8080), Workload Lab (:8091), UI (:3000 or :3005)
```

Optional: populate the isolated live demo environment with real telemetry across all 12 rules:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\seed-demo-lab.ps1
```

### Linux / macOS / WSL2

```bash
make setup && make build && make test && make dev
```

Open the console (`http://localhost:3000`, or `:3005` if `:3000` is in use) and click **Launch Live Workload Lab Demo** (`demo@ghostload.local` / `GhostloadDemo!2026`). Switch between `ecommerce-workload-lab` (real lab telemetry) and `production-external` (genuine empty state with onboarding).

## Distributed Deployment

```bash
cp .env.example .env
docker compose up -d
SPRING_PROFILES_ACTIVE=distributed java -jar services/control-plane/target/ghostload-control-plane-0.2.0.jar
```

Kubernetes and Helm manifests are in [infrastructure/kubernetes/](infrastructure/kubernetes/) and [infrastructure/helm/ghostload/](infrastructure/helm/ghostload/).

## Verified Test & Benchmark Results

Measured locally on Windows 11 (12 cores, 15.67 GB RAM, JDK 21.0.9, Go 1.23.4, Node 24.18.0, `local` profile). Full methodology and bottlenecks: [docs/benchmarks/BENCHMARK_REPORT.md](docs/benchmarks/BENCHMARK_REPORT.md).

| Suite / Metric | Result |
|---|---|
| Java Maven Reactor (`mvn -B test package`) | 5/5 modules built, 12/12 tests passing |
| Go Agent & SDK (`go test ./...`) | Passing, native binary built & live heartbeat verified |
| Python & Node.js SDKs | Passing (`unittest` + `node --test`) |
| Next.js Console | 0 TS errors, 24 routes compiled, 21/21 pages HTTP 200 |
| 11-Service Benchmark (seed `42`) | Precision 100%, Recall 100%, F1 1.00, FPR 0.0%, latency 2.37s |
| API & Async Ingress | `/api/v1/overview` p95 = 24.2 ms; async ingress = 11,694 events/sec |

## Repository Layout

```text
apps/web-console/          Next.js 15 TypeScript UI (21 pages)
services/control-plane/    Java 21 Spring Boot backend (Flyway V1-V7, 12 detectors, APIs)
agents/go-agent/           Go host/container monitoring agent
sdk/{java,go,python,nodejs} Semantic lifecycle & OTLP SDKs
packages/event-contracts/  Versioned v1 DTOs and JSON schema
workload-lab/              Instrumented Java workload app (:8091) + k6 load tests
database/                  PostgreSQL migrations (V1-V7) & ClickHouse DDL
infrastructure/            Docker Compose, Kubernetes, Helm, OTel Collector, Prometheus
tests/end-to-end/          Live end-to-end acceptance verifier
docs/                      Architecture, algorithms, security, runbook, benchmarks, ADRs
```

## Documentation

- [Project Status](PROJECT_STATUS.md) · [Changelog](CHANGELOG.md) · [Roadmap](ROADMAP.md) · [Security](SECURITY.md)
- [PRD](docs/architecture/PRD.md) · [HLD](docs/architecture/HLD.md) · [LLD](docs/architecture/LLD.md) · [Lineage Spec](docs/algorithms/COMPUTATION_LINEAGE_SPEC.md) · [Detection Algorithms](docs/algorithms/DETECTION_ALGORITHMS.md)
- [Threat Model](docs/security/THREAT_MODEL.md) · [Deployment Guide](docs/deployment/DEPLOYMENT_GUIDE.md) · [Runbook](docs/operations/RUNBOOK.md) · [Known Limitations](docs/operations/KNOWN_LIMITATIONS.md) · [Benchmark Report](docs/benchmarks/BENCHMARK_REPORT.md)

## License

Apache 2.0 ([LICENSE](LICENSE)).
