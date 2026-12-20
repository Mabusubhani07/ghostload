-- ============================================================================
-- GHOSTLOAD Phase 5: Cost Intelligence & Controlled Optimization Schema (V4)
-- Multi-currency pricing models (USD/INR), recommendations, approval & rollback
-- ============================================================================

CREATE TABLE pricing_models (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL UNIQUE,
    currency VARCHAR(12) NOT NULL DEFAULT 'USD',
    cpu_per_core_hour DOUBLE PRECISION NOT NULL DEFAULT 0.048,
    memory_per_gib_hour DOUBLE PRECISION NOT NULL DEFAULT 0.006,
    storage_per_gib_month DOUBLE PRECISION NOT NULL DEFAULT 0.10,
    network_egress_per_gib DOUBLE PRECISION NOT NULL DEFAULT 0.09,
    db_query_per_hour DOUBLE PRECISION NOT NULL DEFAULT 0.12,
    reclaimability_factor DOUBLE PRECISION NOT NULL DEFAULT 0.65,
    notes VARCHAR(500),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_price_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_price_env FOREIGN KEY (environment_id) REFERENCES environments(id)
);

CREATE TABLE recommendations (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    finding_id VARCHAR(36) NOT NULL,
    action_type VARCHAR(64) NOT NULL,
    title VARCHAR(256) NOT NULL,
    root_cause TEXT NOT NULL,
    technical_explanation TEXT NOT NULL,
    proposed_implementation TEXT NOT NULL,
    expected_impact TEXT NOT NULL,
    assumptions TEXT NOT NULL,
    operational_risk VARCHAR(24) NOT NULL,
    validation_procedure TEXT NOT NULL,
    rollback_procedure TEXT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PROPOSED',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_rec_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_rec_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT fk_rec_finding FOREIGN KEY (finding_id) REFERENCES findings(id),
    CONSTRAINT uq_rec_finding UNIQUE (finding_id)
);

CREATE TABLE optimization_actions (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    recommendation_id VARCHAR(36),
    finding_id VARCHAR(36),
    action_type VARCHAR(64) NOT NULL,
    target_service VARCHAR(160) NOT NULL,
    target_operation VARCHAR(256) NOT NULL,
    dry_run BOOLEAN NOT NULL DEFAULT TRUE,
    cancellation_contract_verified BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by_email VARCHAR(255) NOT NULL,
    approved_by_email VARCHAR(255),
    rollback_plan TEXT NOT NULL,
    execution_result_json TEXT,
    baseline_avoidable_cpu_ms BIGINT,
    post_action_avoidable_cpu_ms BIGINT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    executed_at TIMESTAMP WITH TIME ZONE,
    rolled_back_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_opt_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_opt_env FOREIGN KEY (environment_id) REFERENCES environments(id)
);

CREATE INDEX idx_opt_org_env ON optimization_actions(organization_id, environment_id, created_at DESC);
