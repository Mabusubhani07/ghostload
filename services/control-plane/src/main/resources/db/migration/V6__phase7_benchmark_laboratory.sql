-- ============================================================================
-- GHOSTLOAD Phase 7: Reproducible Benchmark Laboratory Schema (V6)
-- Stores baseline vs optimized experiments & independent ground-truth metrics
-- ============================================================================

CREATE TABLE benchmark_experiments (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    name VARCHAR(160) NOT NULL,
    mode VARCHAR(24) NOT NULL,
    random_seed BIGINT NOT NULL,
    scenarios_executed INTEGER NOT NULL,
    true_positives INTEGER NOT NULL,
    false_positives INTEGER NOT NULL,
    false_negatives INTEGER NOT NULL,
    true_negatives INTEGER NOT NULL,
    precision_score DOUBLE PRECISION,
    recall_score DOUBLE PRECISION,
    f1_score DOUBLE PRECISION,
    false_positive_rate DOUBLE PRECISION,
    total_measured_cpu_ms BIGINT NOT NULL,
    avoidable_cpu_ms BIGINT NOT NULL,
    detection_latency_ms BIGINT NOT NULL,
    details_json TEXT,
    executed_by_email VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_bench_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_bench_env FOREIGN KEY (environment_id) REFERENCES environments(id)
);

CREATE INDEX idx_bench_org_env ON benchmark_experiments(organization_id, environment_id, created_at DESC);
