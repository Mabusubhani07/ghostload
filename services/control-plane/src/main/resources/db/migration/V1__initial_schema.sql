-- ============================================================================
-- GHOSTLOAD Transactional & Lineage Schema (V1)
-- Compatible with PostgreSQL 16+ (distributed) and H2 PostgreSQL mode (local)
-- ============================================================================

CREATE TABLE organizations (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    slug VARCHAR(120) NOT NULL UNIQUE,
    operating_mode VARCHAR(32) NOT NULL DEFAULT 'OBSERVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE users (
    id VARCHAR(36) PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    full_name VARCHAR(160) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE memberships (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    role VARCHAR(48) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_memberships_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_memberships_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT uq_membership_org_user UNIQUE (organization_id, user_id)
);

CREATE INDEX idx_memberships_user ON memberships(user_id);

CREATE TABLE projects (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    name VARCHAR(120) NOT NULL,
    slug VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_projects_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT uq_project_org_slug UNIQUE (organization_id, slug)
);

CREATE TABLE environments (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    name VARCHAR(80) NOT NULL,
    slug VARCHAR(80) NOT NULL,
    env_type VARCHAR(32) NOT NULL DEFAULT 'DEVELOPMENT',
    is_workload_lab BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_environments_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_environments_project FOREIGN KEY (project_id) REFERENCES projects(id),
    CONSTRAINT uq_env_project_slug UNIQUE (project_id, slug)
);

CREATE TABLE api_credentials (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    name VARCHAR(120) NOT NULL,
    key_prefix VARCHAR(32) NOT NULL,
    key_hash VARCHAR(128) NOT NULL UNIQUE,
    scopes VARCHAR(255) NOT NULL DEFAULT 'telemetry:write',
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    last_used_at TIMESTAMP WITH TIME ZONE,
    created_by_user_id VARCHAR(36),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_cred_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_cred_project FOREIGN KEY (project_id) REFERENCES projects(id),
    CONSTRAINT fk_cred_env FOREIGN KEY (environment_id) REFERENCES environments(id)
);

CREATE INDEX idx_api_cred_env ON api_credentials(environment_id);

CREATE TABLE monitored_services (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    service_name VARCHAR(160) NOT NULL,
    sdk_name VARCHAR(80),
    sdk_version VARCHAR(40),
    first_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    total_operations BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_svc_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_svc_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT uq_svc_env_name UNIQUE (environment_id, service_name)
);

CREATE TABLE computations (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    operation_id VARCHAR(128) NOT NULL,
    trace_id VARCHAR(64),
    root_span_id VARCHAR(32),
    service_name VARCHAR(160) NOT NULL,
    operation_name VARCHAR(256) NOT NULL,
    lifecycle_state VARCHAR(32) NOT NULL,
    mandatory_side_effect BOOLEAN NOT NULL DEFAULT FALSE,
    outcome_achieved BOOLEAN NOT NULL DEFAULT FALSE,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    discarded BOOLEAN NOT NULL DEFAULT FALSE,
    cancellation_reason VARCHAR(256),
    started_at TIMESTAMP WITH TIME ZONE,
    cancelled_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    consumed_at TIMESTAMP WITH TIME ZONE,
    discarded_at TIMESTAMP WITH TIME ZONE,
    duration_ms BIGINT,
    post_cancel_duration_ms BIGINT,
    measured_cpu_ms BIGINT,
    post_cancel_cpu_ms BIGINT,
    telemetry_completeness VARCHAR(32) NOT NULL DEFAULT 'PARTIAL',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_comp_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_comp_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT uq_comp_env_op UNIQUE (environment_id, operation_id)
);

CREATE INDEX idx_comp_org_env_updated ON computations(organization_id, environment_id, updated_at DESC);
CREATE INDEX idx_comp_trace ON computations(environment_id, trace_id);

CREATE TABLE telemetry_spans (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36),
    trace_id VARCHAR(64) NOT NULL,
    span_id VARCHAR(32) NOT NULL,
    parent_span_id VARCHAR(32),
    operation_id VARCHAR(128),
    service_name VARCHAR(160) NOT NULL,
    span_name VARCHAR(256) NOT NULL,
    span_kind VARCHAR(32) NOT NULL,
    status_code VARCHAR(32) NOT NULL,
    status_message VARCHAR(500),
    start_time TIMESTAMP WITH TIME ZONE NOT NULL,
    end_time TIMESTAMP WITH TIME ZONE NOT NULL,
    duration_ms BIGINT NOT NULL,
    attributes_json TEXT,
    ingested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_spans_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_spans_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT uq_span_env_trace_span UNIQUE (environment_id, trace_id, span_id)
);

CREATE INDEX idx_spans_comp ON telemetry_spans(computation_id);
CREATE INDEX idx_spans_trace ON telemetry_spans(environment_id, trace_id);

CREATE TABLE lifecycle_events (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36) NOT NULL,
    event_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(48) NOT NULL,
    event_timestamp TIMESTAMP WITH TIME ZONE NOT NULL,
    ingested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    service_name VARCHAR(160) NOT NULL,
    operation_id VARCHAR(128) NOT NULL,
    operation_name VARCHAR(256),
    trace_id VARCHAR(64),
    span_id VARCHAR(32),
    parent_span_id VARCHAR(32),
    result_id VARCHAR(128),
    consumer_id VARCHAR(128),
    job_id VARCHAR(128),
    message_id VARCHAR(128),
    cancellation_reason VARCHAR(256),
    mandatory_side_effect BOOLEAN,
    duration_ms BIGINT,
    cpu_time_ms BIGINT,
    attributes_json TEXT,
    CONSTRAINT fk_lc_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_lc_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT fk_lc_comp FOREIGN KEY (computation_id) REFERENCES computations(id),
    CONSTRAINT uq_lc_org_event UNIQUE (organization_id, event_id)
);

CREATE INDEX idx_lc_comp_ts ON lifecycle_events(computation_id, event_timestamp);

CREATE TABLE lineage_nodes (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36) NOT NULL,
    node_key VARCHAR(160) NOT NULL,
    node_type VARCHAR(48) NOT NULL,
    label VARCHAR(256) NOT NULL,
    service_name VARCHAR(160),
    status VARCHAR(32) NOT NULL,
    metadata_json TEXT,
    event_timestamp TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_lnode_comp FOREIGN KEY (computation_id) REFERENCES computations(id),
    CONSTRAINT uq_lnode_comp_key UNIQUE (computation_id, node_key)
);

CREATE TABLE lineage_edges (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36) NOT NULL,
    source_node_key VARCHAR(160) NOT NULL,
    target_node_key VARCHAR(160) NOT NULL,
    edge_type VARCHAR(48) NOT NULL,
    label VARCHAR(160),
    event_timestamp TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_ledge_comp FOREIGN KEY (computation_id) REFERENCES computations(id),
    CONSTRAINT uq_ledge_unique UNIQUE (computation_id, source_node_key, target_node_key, edge_type)
);

CREATE TABLE detection_rules (
    rule_id VARCHAR(64) PRIMARY KEY,
    version VARCHAR(32) NOT NULL,
    name VARCHAR(160) NOT NULL,
    category VARCHAR(64) NOT NULL,
    description TEXT NOT NULL,
    required_telemetry TEXT NOT NULL,
    known_limitations TEXT NOT NULL,
    default_thresholds_json TEXT NOT NULL,
    enabled_by_default BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE findings (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36) NOT NULL,
    fingerprint VARCHAR(192) NOT NULL,
    rule_id VARCHAR(64) NOT NULL,
    rule_version VARCHAR(32) NOT NULL,
    category VARCHAR(64) NOT NULL,
    title VARCHAR(256) NOT NULL,
    summary TEXT NOT NULL,
    service_name VARCHAR(160) NOT NULL,
    operation_name VARCHAR(256) NOT NULL,
    severity VARCHAR(24) NOT NULL,
    confidence VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    occurrence_count BIGINT NOT NULL DEFAULT 1,
    post_cancel_duration_ms BIGINT,
    avoidable_cpu_ms BIGINT,
    telemetry_completeness VARCHAR(32) NOT NULL,
    alternative_explanations TEXT,
    suggested_remediation TEXT,
    owner_user_id VARCHAR(36),
    first_detected_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_detected_at TIMESTAMP WITH TIME ZONE NOT NULL,
    resolved_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_find_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_find_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT fk_find_comp FOREIGN KEY (computation_id) REFERENCES computations(id),
    CONSTRAINT fk_find_rule FOREIGN KEY (rule_id) REFERENCES detection_rules(rule_id),
    CONSTRAINT uq_find_env_fingerprint UNIQUE (environment_id, fingerprint)
);

CREATE INDEX idx_findings_org_env ON findings(organization_id, environment_id, last_detected_at DESC);

CREATE TABLE finding_evidence (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    finding_id VARCHAR(36) NOT NULL,
    evidence_type VARCHAR(48) NOT NULL,
    reference_id VARCHAR(128) NOT NULL,
    summary VARCHAR(500) NOT NULL,
    payload_json TEXT,
    observed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_ev_finding FOREIGN KEY (finding_id) REFERENCES findings(id)
);

CREATE INDEX idx_ev_finding ON finding_evidence(finding_id);

CREATE TABLE finding_comments (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    finding_id VARCHAR(36) NOT NULL,
    author_user_id VARCHAR(36) NOT NULL,
    author_email VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_comment_finding FOREIGN KEY (finding_id) REFERENCES findings(id)
);

CREATE TABLE audit_events (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    actor_user_id VARCHAR(36),
    actor_email VARCHAR(255),
    action VARCHAR(96) NOT NULL,
    resource_type VARCHAR(64) NOT NULL,
    resource_id VARCHAR(128),
    details_json TEXT,
    correlation_id VARCHAR(64),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_audit_org FOREIGN KEY (organization_id) REFERENCES organizations(id)
);

CREATE INDEX idx_audit_org_created ON audit_events(organization_id, created_at DESC);

-- Seed built-in GL-RULE-001 definition (real rule metadata, never fake findings)
INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-001',
    '1.0.0',
    'Abandoned Request Detector',
    'ABANDONED_REQUEST',
    'Detects requests that continue executing computation after a verified client disconnection or cancellation without alternate consumers or mandatory side effects.',
    'OPERATION_CANCELLED semantic event plus operation completion timestamp (OTLP span or OPERATION_COMPLETED); RESULT_DISCARDED and cpuTimeMs upgrade confidence to CONFIRMED.',
    'Cannot infer undeclared mandatory side effects; wall-clock post-cancellation duration is reported separately from measured thread CPU time.',
    '{"minPostCancelMs":150,"observationWindowMs":30000}',
    TRUE
);
