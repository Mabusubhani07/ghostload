# Security Policy

## Core Security Principles

1. **Tenant Isolation**: Every protected resource is scoped by `organization_id` (and where applicable `project_id` and `environment_id`). Cross-tenant access is denied at the authorization layer and verified by automated tenant isolation tests.
2. **Scoped Ingestion Credentials**: Telemetry ingestion endpoints authenticate via scoped API keys (`gl_live_<prefix>_<secret>`). Raw keys are shown once at creation and stored strictly as salted cryptographic hashes.
3. **Least-Privilege Telemetry**: GHOSTLOAD SDKs and agents do not capture request bodies, database row payloads, credentials, or PII by default. Attribute redaction rules strip sensitive keys before storage.
4. **Safe-by-Default Operation**: The platform defaults to **Observe** mode. Automated cancellation or optimization actions are never executed without explicit opt-in and an application-defined cancellation contract.
5. **No Committed Secrets**: All environment defaults live in `.env.example` with non-production placeholders.

## Reporting a Vulnerability

Please report suspected security vulnerabilities privately to the project maintainers rather than opening a public issue. Include reproduction steps, affected component/version, and impact assessment.
