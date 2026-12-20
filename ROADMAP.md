# GHOSTLOAD Engineering Roadmap

- **Phase 1 — Architecture and Foundation**: Specs, HLD/LLD, event contracts, DB schemas, local & distributed infrastructure, CI, auth/RBAC, design system.
- **Phase 2 — First Working Vertical Slice**: Java SDK, OTLP & lifecycle ingestion, event correlation, Computation Lineage Engine, Abandoned Request Detector (`GL-RULE-001`), real instrumented Java workload app, full UI evidence drill-down, automated E2E tests.
- **Phase 3 — Computation Intelligence**: Asynchronous message correlation, multi-consumer & delayed consumption tracking, Duplicate Computation, Orphan Background Job, Cache Waste, Database Result Waste, Retry Waste, and Stale Scheduled Task detectors, false-positive suite.
- **Phase 4 — Infrastructure Observability**: Lightweight Go monitoring agent (`agents/go-agent`), container/process metrics, service discovery, interactive Infrastructure Map, non-double-counting Resource Attribution Engine.
- **Phase 5 — Cost and Optimization**: Configurable multi-currency (INR/USD) pricing models, waste ratio & reclaimable savings analytics, Recommendation Engine, Controlled Optimization with dry runs, approvals, and rollbacks.
- **Phase 6 — Enterprise Platform**: Remaining SDKs (Go, Python, Node.js), full RBAC & team permissions, Alert Management, downloadable PDF/CSV/JSON Reports, complete 20-page console coverage.
- **Phase 7 — Workload Laboratory**: Full 11-service distributed e-commerce laboratory, all 10 reproducible scenarios, independent ground-truth evaluator, baseline vs. optimized experiments.
- **Phase 8 — Hardening and Release**: k6 load/performance tests, fault-injection reliability suite, clean-environment installation verification, benchmark report.
