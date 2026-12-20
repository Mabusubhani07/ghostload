# ADR-001: Modular Monolith Core with Extractable Plane Boundaries

## Status
Accepted (Phase 1)

## Problem
GHOSTLOAD spans 18 logical services across 7 architectural planes. Deploying 18 separate Spring Boot JVMs on day one creates high operational overhead, slow iteration, fragile local startup, and unnecessary network serialization before individual scaling bottlenecks exist.

## Requirements
- Clean separation of control, ingestion, lineage, detection, optimization, and reporting planes.
- Independently testable modules with strict package and interface boundaries.
- Ability to extract high-throughput ingestion and stream processing into standalone deployable services as load scales.
- Runnable locally on a single developer workstation without paid cloud services.

## Considered Alternatives
1. **18 independent microservices from Phase 1**: Rejected due to extreme local resource footprint (>16 GB RAM just for JVMs) and premature distributed complexity.
2. **Unstructured single monolith**: Rejected because tight coupling prevents later extraction of the ingestion and detection planes.

## Selected Approach
Implement a **multi-module Maven repository** with shared `packages/event-contracts`, standalone `sdk/java`, standalone `workload-lab/sample-java-app`, and a strictly modular `services/control-plane` whose internal planes communicate through explicit domain interfaces (`TelemetryEventBus`, `LineageProcessor`, `WasteDetectionRule`).

## Trade-offs & Scaling Limitations
- Single-node `local` profile shares JVM memory between ingestion and API queries.
- Mitigated in the `distributed` profile by swapping `InProcessEventBus` for Kafka topics and scaling stateless ingestion replicas independently behind a load balancer.
