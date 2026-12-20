# Contributing to GHOSTLOAD

## Engineering Standards

- **Zero Fabricated Metrics**: Every value displayed in the console or returned by an API must come from real persisted telemetry or state. When data is missing, return `unavailable` or `unknown`.
- **Evidence-First Detections**: Every waste detection rule must attach concrete traces, spans, or semantic lifecycle events, document its limitations, and validate false-positive resistance against mandatory side-effect workloads.
- **Reproducible Verification**: Changes to backend modules, SDKs, schemas, or frontend views must include automated tests and be verified against live running services.

## Local Development Workflow

See [README.md](README.md) for prerequisite checks, build commands (`scripts/ghostload.ps1` on Windows or `Makefile` on POSIX/WSL2), and running the full test suite.
