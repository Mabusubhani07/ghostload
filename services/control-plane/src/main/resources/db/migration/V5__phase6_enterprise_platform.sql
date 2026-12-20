-- ============================================================================
-- GHOSTLOAD Phase 6: Enterprise Platform Schema (V5)
-- Alerts, downloadable reports metadata, and environment retention settings
-- ============================================================================

CREATE TABLE alert_rules (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    name VARCHAR(160) NOT NULL,
    metric_type VARCHAR(64) NOT NULL,
    threshold_value DOUBLE PRECISION NOT NULL,
    severity VARCHAR(24) NOT NULL DEFAULT 'HIGH',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_ar_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_ar_env FOREIGN KEY (environment_id) REFERENCES environments(id)
);

CREATE TABLE alert_events (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    alert_rule_id VARCHAR(36) NOT NULL,
    severity VARCHAR(24) NOT NULL,
    title VARCHAR(256) NOT NULL,
    message TEXT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    acknowledged_by_email VARCHAR(255),
    triggered_at TIMESTAMP WITH TIME ZONE NOT NULL,
    acknowledged_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_ae_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_ae_rule FOREIGN KEY (alert_rule_id) REFERENCES alert_rules(id)
);

CREATE INDEX idx_ae_org_env ON alert_events(organization_id, environment_id, triggered_at DESC);

CREATE TABLE generated_reports (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    report_type VARCHAR(48) NOT NULL,
    format VARCHAR(16) NOT NULL,
    generated_by_email VARCHAR(255) NOT NULL,
    findings_included INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_rep_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_rep_env FOREIGN KEY (environment_id) REFERENCES environments(id)
);

CREATE TABLE platform_settings (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL UNIQUE,
    retention_days INTEGER NOT NULL DEFAULT 30,
    observation_window_ms BIGINT NOT NULL DEFAULT 30000,
    abandoned_min_post_cancel_ms BIGINT NOT NULL DEFAULT 150,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_set_org FOREIGN KEY (organization_id) REFERENCES organizations(id)
);
