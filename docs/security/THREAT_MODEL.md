# Security Threat Model — GHOSTLOAD

## 1. Trust Boundaries
1. **Browser <-> Control Plane API**: Authenticated via signed HS256/RS256 JWT tokens; strict CORS, input validation, RBAC role checks, and organization membership enforcement.
2. **Instrumented Services / Agents <-> Telemetry Ingestion Plane**: Authenticated via environment-scoped ingestion credentials (`X-Ghostload-Key`). Keys are hashed with SHA-256 + server pepper; plaintext keys are never persisted.
3. **Tenant-to-Tenant Boundary**: Logical isolation enforced in every service and repository query using verified `organization_id` derived from the authenticated principal or credential scope.

## 2. Key Threats & Mitigations

| Threat | Mitigation |
|---|---|
| Cross-tenant IDOR (accessing another org's findings/computations by UUID) | Every read/write endpoint resolves tenant membership from the JWT principal and verifies `entity.organizationId == authorizedOrgId`. Covered by automated `TenantIsolationIntegrationTest`. |
| Credential leakage from database compromise | Ingestion keys are generated with `SecureRandom` (256 bits entropy), displayed once, and stored only as salted SHA-256 digests (`key_hash`) + non-secret display prefix (`key_prefix`). |
| Sensitive payload leakage in telemetry | SDK does not collect HTTP bodies or DB row values. Ingestion server redacts attribute keys matching sensitive patterns (`password`, `secret`, `token`, `authorization`, `cookie`, `apikey`, `ssn`, `card`). |
| Telemetry flood / DoS against monitored app or ingestion | SDK uses bounded in-memory ring buffer with non-blocking drop on overflow. Ingestion endpoints enforce payload size limits and bounded async worker queues. |
| Unauthorized destructive optimization | Default mode is `OBSERVE`. No automatic process/query termination exists without explicit opt-in and cancellation contract. |
| Audit tampering / repudiation | All auth events, org/project/env creations, credential creations/revocations, and finding status changes emit immutable `audit_events` records with actor, timestamp, and correlation ID. |
