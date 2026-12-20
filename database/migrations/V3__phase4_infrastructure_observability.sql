-- ============================================================================
-- GHOSTLOAD Phase 4: Infrastructure Observability Schema (V3)
-- Agent registry, resource measurements (non-double-counted), observed topology
-- ============================================================================

CREATE TABLE agents (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    agent_id VARCHAR(128) NOT NULL,
    hostname VARCHAR(160) NOT NULL,
    service_name VARCHAR(160),
    agent_version VARCHAR(40) NOT NULL,
    os_name VARCHAR(64),
    arch VARCHAR(32),
    cpu_cores INTEGER,
    memory_limit_bytes BIGINT,
    status VARCHAR(32) NOT NULL DEFAULT 'ONLINE',
    dropped_telemetry_count BIGINT NOT NULL DEFAULT 0,
    last_cpu_utilization DOUBLE PRECISION,
    last_memory_used_bytes BIGINT,
    first_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_heartbeat_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_agent_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_agent_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT uq_agent_env_aid UNIQUE (environment_id, agent_id)
);

CREATE INDEX idx_agents_org_env ON agents(organization_id, environment_id, last_heartbeat_at DESC);

CREATE TABLE resource_measurements (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    agent_id VARCHAR(128),
    service_name VARCHAR(160) NOT NULL,
    computation_id VARCHAR(36),
    measurement_type VARCHAR(32) NOT NULL DEFAULT 'DIRECT',
    cpu_core_seconds DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    memory_byte_seconds BIGINT NOT NULL DEFAULT 0,
    network_ingress_bytes BIGINT NOT NULL DEFAULT 0,
    network_egress_bytes BIGINT NOT NULL DEFAULT 0,
    disk_read_bytes BIGINT NOT NULL DEFAULT 0,
    disk_write_bytes BIGINT NOT NULL DEFAULT 0,
    container_runtime_ms BIGINT NOT NULL DEFAULT 0,
    window_ms BIGINT NOT NULL DEFAULT 10000,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_resm_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_resm_env FOREIGN KEY (environment_id) REFERENCES environments(id)
);

CREATE INDEX idx_resm_org_env_ts ON resource_measurements(organization_id, environment_id, recorded_at DESC);

CREATE TABLE service_dependencies (
    id VARCHAR(36) PRIMARY KEY,
    organization_id VARCHAR(36) NOT NULL,
    environment_id VARCHAR(36) NOT NULL,
    source_service VARCHAR(160) NOT NULL,
    target_name VARCHAR(160) NOT NULL,
    target_type VARCHAR(48) NOT NULL,
    edge_kind VARCHAR(48) NOT NULL,
    call_count BIGINT NOT NULL DEFAULT 1,
    total_duration_ms BIGINT NOT NULL DEFAULT 0,
    last_observed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_dep_org FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT fk_dep_env FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT uq_dep_edge UNIQUE (environment_id, source_service, target_name, target_type)
);

CREATE INDEX idx_dep_org_env ON service_dependencies(organization_id, environment_id);
