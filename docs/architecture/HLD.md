# High-Level Design (HLD) — GHOSTLOAD

## 1. Architectural Planes

GHOSTLOAD separates responsibilities into seven logical planes:

1. **Control Plane**: Authentication, RBAC, organizations, projects, environments, scoped ingestion credentials, audit logs, and rule configuration.
2. **Telemetry Ingestion Plane**: High-throughput OTLP HTTP/JSON trace ingestion and GHOSTLOAD semantic lifecycle event ingestion with credential authentication, validation, redaction, deduplication, and bounded load-shedding queues.
3. **Data Processing Plane**: Asynchronous event dispatch (`InProcessEventBus` in `local` profile; Apache Kafka in `distributed` profile) with idempotent consumers and exponential backoff retries.
4. **Computational Intelligence Plane**: Computation Lineage Engine (directed graph construction & lifecycle state transitions) and Waste Detection Engine (extensible rule evaluator).
5. **Storage Plane**: PostgreSQL for transactional entities, lineage state, findings, and audit logs; ClickHouse for high-volume analytical telemetry (distributed profile); Redis for deduplication/ephemeral caching.
6. **Optimization Plane**: Recommendation generation, controlled optimization workflows (Observe / Recommend / Controlled Optimization), approvals, and rollbacks.
7. **Visualization Plane**: Enterprise Next.js dark-first web console consuming versioned `/api/v1` REST APIs.

## 2. System Architecture Diagram

```mermaid
flowchart LR
    subgraph Monitored["Monitored Applications & Workload Lab"]
        App["Instrumented Java Service\n(OTLP + Ghostload Java SDK)"]
    end

    subgraph Ingestion["Telemetry Ingestion Plane"]
        OTLP["OTLP HTTP Receiver\n/api/v1/telemetry/otlp/v1/traces"]
        LC["Lifecycle Receiver\n/api/v1/telemetry/lifecycle"]
        Dedup["Auth, Redaction &\nIdempotent Deduplicator"]
    end

    subgraph Processing["Data Processing Plane"]
        Bus["Event Bus\n(Bounded Async Queue / Kafka)"]
    end

    subgraph Intelligence["Computational Intelligence Plane"]
        Lineage["Computation Lineage Engine\n(Graph + Lifecycle State Machine)"]
        Detector["Waste Detection Engine\n(GL-RULE-001..012)"]
    end

    subgraph Storage["Storage Plane"]
        PG["PostgreSQL\n(Control, Lineage, Findings, Audit)"]
        CH["ClickHouse\n(High-Volume Telemetry - Distributed)"]
    end

    subgraph Control["Control & Visualization Planes"]
        API["Control Plane REST API\n(/api/v1/*)"]
        UI["Enterprise Web Console\n(Next.js + React Flow + TanStack)"]
    end

    App -->|"X-Ghostload-Key"| OTLP
    App -->|"X-Ghostload-Key"| LC
    OTLP --> Dedup
    LC --> Dedup
    Dedup --> Bus
    Bus --> Lineage
    Lineage --> PG
    Dedup -.->|"Distributed Profile"| CH
    Lineage --> Detector
    Detector --> PG
    API --> PG
    UI -->|"JWT Bearer"| API
```

## 3. End-to-End Vertical Slice Sequence (Abandoned Request Detection)

```mermaid
sequenceDiagram
    participant Client as Caller / Load Generator
    participant App as Instrumented Java Service
    participant SDK as Ghostload Java SDK
    participant Ingest as Ingestion Controller
    participant Lineage as Computation Lineage Engine
    participant Detect as Abandoned Request Detector
    participant DB as PostgreSQL

    Client->>App: GET /api/reports/expensive?mode=inefficient
    App->>SDK: startOperation(opId, traceId, spanId)
    SDK-->>Ingest: LifecycleEvent(OPERATION_STARTED)
    Client--xApp: TCP Disconnect / Cancellation at t=150ms
    App->>SDK: markOperationCancelled(opId, reason="CLIENT_DISCONNECTED")
    SDK-->>Ingest: LifecycleEvent(OPERATION_CANCELLED)
    Note over App: Inefficient path ignores cancellation<br/>and computes for +900ms more
    App->>SDK: markResultDiscarded(opId, resultId, reason="CLIENT_GONE")
    App->>SDK: completeOperation(opId, cpuTimeMs, wallTimeMs)
    SDK-->>Ingest: LifecycleEvents + OTLP Trace Spans
    Ingest->>Lineage: Deduplicated Events
    Lineage->>DB: Upsert Computation Node, Edges & Timeline
    Lineage->>Detect: Evaluate(ComputationContext)
    Detect->>Detect: Verify postCancelDuration >= threshold<br/>& mandatorySideEffect == false<br/>& consumed == false
    Detect->>DB: Persist Finding(GL-RULE-001, CONFIRMED) + Evidence
```

## 4. Delivery Guarantees & Failure Behavior
- **Ingestion**: At-least-once delivery from SDKs with bounded client-side ring buffer; when the queue is full, the SDK sheds telemetry and increments `droppedEvents` rather than blocking application threads.
- **Deduplication**: Every event carries `(organization_id, event_id)`; duplicate deliveries are silently ignored via database unique constraints / idempotency tracking.
- **Failure Isolation**: Unavailability of GHOSTLOAD ingestion never fails monitored application requests (strict client timeouts + async fire-and-forget batching).
- **Exact-Once Disclaimer**: GHOSTLOAD provides **at-least-once ingestion with idempotent state convergence**, not end-to-end exactly-once stream semantics.
