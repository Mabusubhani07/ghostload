-- ============================================================================
-- GHOSTLOAD Phase 3: Computation Intelligence Schema (V2)
-- Multi-consumer tracking, async job/message correlation, cache & query analytics
-- ============================================================================

ALTER TABLE computations ADD COLUMN equivalence_key VARCHAR(192);
ALTER TABLE computations ADD COLUMN data_version VARCHAR(96);
ALTER TABLE computations ADD COLUMN idempotency_key VARCHAR(128);
ALTER TABLE computations ADD COLUMN retry_attempt INTEGER NOT NULL DEFAULT 0;
ALTER TABLE computations ADD COLUMN consumer_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE computations ADD COLUMN parent_computation_id VARCHAR(36);
ALTER TABLE computations ADD COLUMN message_id VARCHAR(128);
ALTER TABLE computations ADD COLUMN job_id VARCHAR(128);

CREATE INDEX idx_comp_equiv ON computations(environment_id, service_name, equivalence_key, updated_at DESC);
CREATE INDEX idx_comp_idem ON computations(environment_id, idempotency_key);
CREATE INDEX idx_comp_msg ON computations(environment_id, message_id);
CREATE INDEX idx_comp_job ON computations(environment_id, job_id);

CREATE TABLE computation_results (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36) NOT NULL,
    result_id VARCHAR(128) NOT NULL,
    state VARCHAR(32) NOT NULL DEFAULT 'PRODUCED',
    expected_consumers INTEGER NOT NULL DEFAULT 1,
    consumer_count INTEGER NOT NULL DEFAULT 0,
    consumers_json TEXT,
    produced_at TIMESTAMP WITH TIME ZONE NOT NULL,
    first_consumed_at TIMESTAMP WITH TIME ZONE,
    discarded_at TIMESTAMP WITH TIME ZONE,
    discard_reason VARCHAR(256),
    CONSTRAINT fk_res_comp FOREIGN KEY (computation_id) REFERENCES computations(id),
    CONSTRAINT uq_res_comp_rid UNIQUE (computation_id, result_id)
);

CREATE TABLE background_jobs (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    job_id VARCHAR(128) NOT NULL,
    origin_computation_id VARCHAR(36),
    execution_computation_id VARCHAR(36),
    service_name VARCHAR(160) NOT NULL,
    job_name VARCHAR(256) NOT NULL,
    state VARCHAR(32) NOT NULL DEFAULT 'SCHEDULED',
    compensation_or_audit BOOLEAN NOT NULL DEFAULT FALSE,
    invalidation_reason VARCHAR(256),
    scheduled_at TIMESTAMP WITH TIME ZONE,
    invalidated_at TIMESTAMP WITH TIME ZONE,
    started_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    duration_ms BIGINT,
    cpu_time_ms BIGINT,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_job_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_job_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT uq_job_env_jid UNIQUE (environment_id, job_id)
);

CREATE INDEX idx_jobs_org_env ON background_jobs(organization_id, environment_id, updated_at DESC);

CREATE TABLE cache_entries (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36),
    service_name VARCHAR(160) NOT NULL,
    cache_key VARCHAR(192) NOT NULL,
    size_bytes BIGINT NOT NULL DEFAULT 0,
    ttl_ms BIGINT NOT NULL DEFAULT 0,
    fill_cost_ms BIGINT NOT NULL DEFAULT 0,
    access_count BIGINT NOT NULL DEFAULT 0,
    hit_count BIGINT NOT NULL DEFAULT 0,
    miss_count BIGINT NOT NULL DEFAULT 0,
    expired_unused BOOLEAN NOT NULL DEFAULT FALSE,
    expiry_reason VARCHAR(256),
    inserted_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_accessed_at TIMESTAMP WITH TIME ZONE,
    expired_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_cache_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_cache_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT uq_cache_env_key UNIQUE (environment_id, service_name, cache_key)
);

CREATE INDEX idx_cache_org_env ON cache_entries(organization_id, environment_id, inserted_at DESC);

CREATE TABLE query_executions (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    computation_id VARCHAR(36) NOT NULL,
    service_name VARCHAR(160) NOT NULL,
    query_fingerprint VARCHAR(256) NOT NULL,
    execution_time_ms BIGINT NOT NULL DEFAULT 0,
    rows_returned INTEGER NOT NULL DEFAULT 0,
    rows_used INTEGER NOT NULL DEFAULT 0,
    write_operation BOOLEAN NOT NULL DEFAULT FALSE,
    result_discarded BOOLEAN NOT NULL DEFAULT FALSE,
    executed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_qexec_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_qexec_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT fk_qexec_comp FOREIGN KEY (computation_id) REFERENCES computations(id)
);

CREATE INDEX idx_qexec_org_env ON query_executions(organization_id, environment_id, executed_at DESC);
CREATE INDEX idx_qexec_comp_fp ON query_executions(computation_id, query_fingerprint);

-- Seed Phase 3 built-in detection rules (metadata only, zero fake findings)
INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-002',
    '1.0.0',
    'Duplicate Computation Detector',
    'DUPLICATE_COMPUTATION',
    'Detects repeated equivalent read computations executing within a short deduplication window with matching equivalenceKey and dataVersion.',
    'OPERATION_STARTED / OPERATION_COMPLETED with explicit equivalenceKey (and optional dataVersion).',
    'Does not flag operations without an explicit equivalenceKey or when dataVersion changes; mandatorySideEffect operations are excluded.',
    '{"windowMs":5000,"minDuplicateCount":3}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-003',
    '1.0.0',
    'Orphan Background Job Detector',
    'ORPHAN_BACKGROUND_JOB',
    'Detects background jobs that execute after their originating operation or job was explicitly invalidated or cancelled.',
    'BACKGROUND_JOB_REGISTERED, BACKGROUND_JOB_INVALIDATED, and BACKGROUND_JOB_STARTED/COMPLETED sharing jobId.',
    'Jobs marked compensationOrAudit=true (refunds, cleanup, audit logs) are explicitly excluded to prevent false positives.',
    '{"excludeCompensationJobs":true}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-004',
    '1.0.0',
    'Cache Waste Detector',
    'CACHE_WASTE',
    'Detects cached objects that expire or are evicted without ever being accessed (zero hits) despite significant fill cost or memory residency.',
    'CACHE_INSERTED, CACHE_ACCESSED, and CACHE_EXPIRED events sharing cacheKey.',
    'Entries that have not yet emitted an expiration/eviction event are never prematurely flagged as unused.',
    '{"minFillCostMs":50,"minSizeBytes":65536}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-005',
    '1.0.0',
    'Database Result Waste Detector',
    'DATABASE_RESULT_WASTE',
    'Detects read queries whose results are explicitly discarded, severe over-fetching (<5% row utilization on >=500 rows), or N+1 repeated identical queries within a single computation.',
    'QUERY_EXECUTED semantic events with normalized queryFingerprint, executionMs, rowsReturned, rowsUsed, and resultDiscarded.',
    'Write queries (INSERT/UPDATE/DELETE) and mandatorySideEffect operations are excluded.',
    '{"minDiscardedQueryMs":50,"overfetchMinRows":500,"overfetchMaxUtilization":0.05,"nPlusOneThreshold":10}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-006',
    '1.0.0',
    'Retry Waste Detector',
    'RETRY_WASTE',
    'Detects excessive retry amplification (>=3 retry attempts) or duplicate retries executing after an equivalent idempotencyKey already succeeded.',
    'OPERATION_RETRIED events with retryAttempt and idempotencyKey.',
    'Legitimate single transient recovery retries (retryAttempt <= 2 without duplicate post-success execution) are excluded.',
    '{"maxBenignRetryAttempt":2}',
    TRUE
);
