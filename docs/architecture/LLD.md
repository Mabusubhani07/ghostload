# Low-Level Design (LLD) — GHOSTLOAD

## 1. Multi-Module Repository Layout

| Module | Tech | Responsibility |
|---|---|---|
| `packages/event-contracts` | Java 21 / JSON | Immutable `v1` DTOs and enums shared between SDKs, ingestion, lineage, and detection |
| `sdk/java` | Java 21 | `GhostloadClient`, `OperationHandle`, async batching dispatcher, load-shedding buffer, OTLP span exporter |
| `services/control-plane` | Java 21 / Spring Boot 3.4 | Modular control plane, ingestion plane, lineage engine, detection engine, findings, audit |
| `workload-lab/sample-java-app` | Java 21 / Spring Boot 3.4 | Real instrumented HTTP service demonstrating abandoned requests, proper cancellation, and mandatory side effects |
| `apps/web-console` | Next.js / React / TS | Enterprise dark-first UI console |

## 2. Core Transactional Entity Relationship Diagram

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ MEMBERSHIPS : has
    USERS ||--o{ MEMBERSHIPS : belongs_to
    ORGANIZATIONS ||--o{ PROJECTS : owns
    PROJECTS ||--o{ ENVIRONMENTS : contains
    ENVIRONMENTS ||--o{ API_CREDENTIALS : authorizes
    ENVIRONMENTS ||--o{ SERVICES : registers
    ENVIRONMENTS ||--o{ COMPUTATIONS : tracks
    COMPUTATIONS ||--o{ LINEAGE_NODES : contains
    COMPUTATIONS ||--o{ LINEAGE_EDGES : links
    COMPUTATIONS ||--o{ TELEMETRY_SPANS : records
    COMPUTATIONS ||--o{ LIFECYCLE_EVENTS : logs
    ENVIRONMENTS ||--o{ DETECTION_RULES : configures
    ENVIRONMENTS ||--o{ FINDINGS : surfaces
    FINDINGS ||--o{ FINDING_EVIDENCE : justified_by
    FINDINGS ||--o{ FINDING_COMMENTS : discussed_in
    ORGANIZATIONS ||--o{ AUDIT_EVENTS : audits
```

## 3. Versioned REST API Surface (`/api/v1`)

- **Auth**: `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/auth/me`
- **Organizations & Tenancy**: `GET/POST /api/v1/organizations`, `GET/POST /api/v1/organizations/{orgId}/projects`, `GET/POST /api/v1/projects/{projectId}/environments`
- **Ingestion Credentials**: `GET/POST /api/v1/environments/{envId}/credentials`, `POST /api/v1/credentials/{credId}/revoke`
- **Telemetry Ingestion (API Key Auth)**:
  - `POST /api/v1/telemetry/otlp/v1/traces` (OTLP/HTTP JSON `ExportTraceServiceRequest`)
  - `POST /api/v1/telemetry/lifecycle` (GHOSTLOAD v1 semantic lifecycle batch)
  - `POST /api/v1/telemetry/ping` (Connectivity verification for onboarding step 6)
- **Overview & Services**: `GET /api/v1/overview`, `GET /api/v1/services`
- **Computations & Lineage**: `GET /api/v1/computations`, `GET /api/v1/computations/{computationId}`, `GET /api/v1/computations/{computationId}/lineage`
- **Findings & Detection Rules**: `GET /api/v1/findings`, `GET /api/v1/findings/{findingId}`, `PATCH /api/v1/findings/{findingId}/status`, `POST /api/v1/findings/{findingId}/comments`, `GET /api/v1/rules`
- **Audit & Health**: `GET /api/v1/audit`, `GET /api/v1/health`

## 4. Security & Tenant Isolation Enforcement
- Every JWT carries `userId`, `email`, and is checked on every request against `memberships` for the requested `organizationId` (and derived `projectId`/`environmentId`).
- Ingestion endpoints resolve `(organizationId, projectId, environmentId)` strictly from the SHA-256+pepper hash of `X-Ghostload-Key`, ignoring any client-supplied tenant IDs in payloads.
- Sensitive span/lifecycle attributes matching `(password|secret|token|authorization|cookie|credit_card|ssn|api_key)` are redacted prior to persistence.
