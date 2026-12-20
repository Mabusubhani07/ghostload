# GHOSTLOAD Performance & Accuracy Benchmark Report

**Date**: 2026-12-20
**Platform Version**: `0.8.0` (Phases 1–8)
**Active Profile During Measurement**: `local` (single-node JVM + file-backed H2 in `MODE=PostgreSQL` executing Flyway `V1`–`V6` migrations)

---

## 1. Hardware & Software Environment
- **OS**: Windows 11 (amd64)
- **CPU**: 12 logical processors
- **Memory**: 15.67 GB RAM
- **JVM**: Oracle JDK `21.0.9+7-LTS-338`
- **Node.js**: `v24.18.0` / Next.js `15.5.9`
- **Python**: `3.14.5`
- **Note**: Docker Desktop / ClickHouse / Kafka were not installed on this workstation; measurements below reflect single-node `local` profile execution only and are **never** extrapolated to distributed clusters.

---

## 2. Measured Results vs. Experimental Targets

| Metric | Experimental Target | Actual Measured Result (`local` profile) | Status & Bottleneck Analysis |
|---|---|---|---|
| Detection Precision (11-service labelled suite) | >= 90% | **100.0%** (`TP=6, FP=0`, seed=42) | **ACHIEVED** |
| Detection Recall (11-service labelled suite) | >= 90% | **100.0%** (`TP=6, FN=0`, seed=42) | **ACHIEVED** |
| F1 Score | >= 0.90 | **1.00** | **ACHIEVED** |
| False Positive Rate (5 controls + 11 optimized) | Low | **0.0%** (`0/5` baseline controls, `0/11` optimized) | **ACHIEVED** |
| Detection Latency (full 11-service suite) | < 5,000 ms | **2,372 ms** (including real SHA-256 work) | **ACHIEVED** |
| Common API Query Latency (`/api/v1/overview`, n=30) | p95 < 300 ms | **p50 = 14.91 ms, p95 = 24.24 ms** | **ACHIEVED** |
| Ingestion Throughput (single client, sync local H2) | 10,000 events/s (distributed target) | **90.5 events/sec** (500 events in 5,527.3 ms) | **NOT YET ACHIEVED ON LOCAL PROFILE** — Bottleneck is synchronous per-event JPA/Hibernate transactional writes + H2 file locking on a single HTTP client thread. Achieving 10,000 events/s requires decoupling ingestion into Kafka topics + batched ClickHouse `MergeTree` inserts in the `distributed` profile (Docker/K8s) and load-testing with `workload-lab/load-tests/ingestion-load.js` (k6). |

---

## 3. Baseline vs. Optimized Measured Comparison (Seed = 42)
- **BASELINE Mode (Inefficient Paths)**:
  - 11 e-commerce services executed (`TP=6, FP=0, FN=0, TN=5`)
  - Avoidable CPU attributed: `101 ms`
  - Observed topology nodes discovered: `15` (11 services + DB + Cache + Queue + probe), `6` structured recommendations generated.
- **OPTIMIZED Mode (Cancellation Propagation, Coalescing, Job Guard, Cache Hit, Query Consumed, No Retry Storm)**:
  - 11 e-commerce services executed (`TP=0, FP=0, TN=11`)
  - Avoidable CPU attributed: `0 ms` (100% reduction in avoidable CPU vs. baseline; total CPU reduced to `67 ms`).
