-- ============================================================================
-- GHOSTLOAD ClickHouse Analytical Schema (Distributed Profile)
-- Partitioned by day with configurable 30-day default TTL
-- ============================================================================

CREATE DATABASE IF NOT EXISTS ghostload_analytics;

CREATE TABLE IF NOT EXISTS ghostload_analytics.telemetry_spans (
    organization_id String,
    environment_id String,
    trace_id String,
    span_id String,
    parent_span_id String,
    operation_id String,
    service_name LowCardinality(String),
    span_name String,
    span_kind LowCardinality(String),
    status_code LowCardinality(String),
    start_time DateTime64(3, 'UTC'),
    end_time DateTime64(3, 'UTC'),
    duration_ms UInt64,
    attributes Map(String, String),
    ingested_at DateTime64(3, 'UTC') DEFAULT now64(3)
)
ENGINE = MergeTree()
PARTITION BY toYYYYMMDD(start_time)
ORDER BY (organization_id, environment_id, service_name, start_time, trace_id, span_id)
TTL toDateTime(start_time) + INTERVAL 30 DAY;

CREATE TABLE IF NOT EXISTS ghostload_analytics.lifecycle_events (
    organization_id String,
    environment_id String,
    event_id String,
    event_type LowCardinality(String),
    event_timestamp DateTime64(3, 'UTC'),
    service_name LowCardinality(String),
    operation_id String,
    trace_id String,
    span_id String,
    result_id String,
    consumer_id String,
    mandatory_side_effect UInt8,
    duration_ms UInt64,
    cpu_time_ms UInt64,
    cancellation_reason String,
    attributes Map(String, String),
    ingested_at DateTime64(3, 'UTC') DEFAULT now64(3)
)
ENGINE = MergeTree()
PARTITION BY toYYYYMMDD(event_timestamp)
ORDER BY (organization_id, environment_id, operation_id, event_timestamp, event_id)
TTL toDateTime(event_timestamp) + INTERVAL 30 DAY;
