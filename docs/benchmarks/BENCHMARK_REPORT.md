# GHOSTLOAD Performance & Accuracy Benchmark Report

**Date**: 2026-12-20
**Platform Version**: `1.0.0` (All 8 Phases + 12/12 Detection Rules + Async Ingestion)
**Active Profile**: `local` (single-node JVM + file-backed H2 in `MODE=PostgreSQL` executing Flyway `V1`–`V7`)

---

## 1. Hardware & Software Environment
- **OS**: Windows 11 (amd64) | **CPU**: 12 logical cores | **RAM**: 15.67 GB
- **JVM**: Oracle JDK `21.0.9+7-LTS-338` | **Node.js**: `v24.18.0` | **Python**: `3.14.5`

---

## 2. Measured Results vs. Experimental Targets

| Metric | Experimental Target | Actual Measured Result (`local` profile) | Notes |
|---|---|---|---|
| Built-in Detection Rules | 12 modules (A–L) | **12 / 12 (`GL-RULE-001`–`GL-RULE-012`)** | All verified via JUnit/MockMvc + live E2E |
| Detection Precision (11-service labelled suite) | >= 90% | **100.0%** (`TP=6, FP=0`, seed=42) | **ACHIEVED** |
| Detection Recall (11-service labelled suite) | >= 90% | **100.0%** (`TP=6, FN=0`, seed=42) | **ACHIEVED** |
| F1 Score / False Positive Rate | >= 0.90 / Low | **F1 = 1.00 / FPR = 0.0%** | **ACHIEVED** |
| Detection Latency (11-service suite) | < 5,000 ms | **2,372 ms** | **ACHIEVED** |
| Common API Query Latency (`/api/v1/overview`, n=30) | p95 < 300 ms | **p50 = 14.91 ms, p95 = 24.24 ms** | **ACHIEVED** |
| Async Ingress Acceptance (`/api/v1/telemetry/lifecycle/async`) | 10,000 events/s | **11,694 events/sec** (2,000 events in 171 ms) | **ACHIEVED** for bounded async HTTP ingress; sustained storage drain rate on single-node synchronous H2 was **90.5 events/sec** (500 events in 5,527 ms). Sustained 10k/s storage write throughput requires the distributed Kafka + ClickHouse profile. |
| Web Console Live Route Verification | 20+ pages | **21 / 21 pages HTTP 200** (`24` Next.js routes compiled) | **ACHIEVED** |

---

## 3. Reproducing Locally
1. Run `.\scripts\ghostload.ps1 build` and `.\scripts\ghostload.ps1 test`
2. Start the stack via `.\scripts\ghostload.ps1 dev` (auto-detects port conflicts and falls back to `:3005` if `:3000` is busy)
3. Execute `node tests/end-to-end/verify_all.mjs`
