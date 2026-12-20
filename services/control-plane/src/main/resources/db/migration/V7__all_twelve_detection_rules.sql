-- ============================================================================
-- GHOSTLOAD Phase 8 Completion: Detection Rules GL-RULE-007 through GL-RULE-012 (V7)
-- ============================================================================

ALTER TABLE computations ADD COLUMN invalidated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE computations ADD COLUMN scheduled_task BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE computations ADD COLUMN allocated_bytes BIGINT;

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-007',
    '1.0.0',
    'Message Processing Waste Detector',
    'MESSAGE_PROCESSING_WASTE',
    'Detects duplicate message processing (>=2 consumers/attempts processing the same messageId) or processing of invalidated/expired messages.',
    'MESSAGE_CONSUMED events with messageId (and optional cancellation/invalidation status).',
    'Intentional fan-out pub/sub topics with distinct consumer groups should use group-scoped messageIds.',
    '{"minDuplicateDeliveries":2}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-008',
    '1.0.0',
    'Unnecessary Service Call Detector',
    'UNNECESSARY_SERVICE_CALL',
    'Detects downstream external/service calls whose parent computation result was explicitly discarded or superseded without mandatory side effects.',
    'DEPENDENCY_REGISTERED or OTLP CLIENT spans correlated with RESULT_DISCARDED.',
    'Cannot infer undeclared write side effects on third-party APIs; mark required calls with mandatorySideEffect=true.',
    '{"minDownstreamCalls":1}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-009',
    '1.0.0',
    'Resource Overprovisioning Detector',
    'RESOURCE_OVERPROVISIONING',
    'Compares configured container/host CPU and memory limits against observed agent utilization and recommends rightsizing with a 35% safety margin.',
    'Agent heartbeats reporting cpuCores, memoryLimitBytes, lastCpuUtilization, and lastMemoryUsedBytes.',
    'Short observation windows may miss seasonal or monthly traffic peaks; review historical peak SLOs before resizing.',
    '{"maxUnderutilizedCpuRatio":0.15,"maxUnderutilizedMemRatio":0.20,"safetyMargin":0.35}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-010',
    '1.0.0',
    'Stale Scheduled Task Detector',
    'STALE_SCHEDULED_TASK',
    'Detects recurring scheduled tasks that execute repeatedly (>=3 runs) without any downstream consumption or business outcome.',
    'Scheduled task operations (attributes["scheduled.task"]="true") with completion and consumption lifecycle signals.',
    'Scheduled maintenance tasks that perform side effects without downstream consumers should emit OUTCOME_ACHIEVED or mandatorySideEffect=true.',
    '{"minUnconsumedRuns":3}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-011',
    '1.0.0',
    'Computation After Invalidation Detector',
    'COMPUTATION_AFTER_INVALIDATION',
    'Detects operations whose input assumptions became invalid mid-execution (INPUT_INVALIDATED) yet continued executing past threshold.',
    'INPUT_INVALIDATED and OPERATION_COMPLETED timestamps on the same operationId.',
    'Operations with mandatorySideEffect=true are excluded.',
    '{"minPostInvalidationMs":100}',
    TRUE
);

INSERT INTO detection_rules (
    rule_id, version, name, category, description,
    required_telemetry, known_limitations, default_thresholds_json, enabled_by_default
) VALUES (
    'GL-RULE-012',
    '1.0.0',
    'Redundant Data Transfer Detector',
    'REDUNDANT_DATA_TRANSFER',
    'Detects oversized payload generation or transfers (>=1 MiB) that are explicitly discarded or have <10% reported field utilization.',
    'allocatedBytes on lifecycle events combined with RESULT_DISCARDED or attributes["payload.utilization"].',
    'Requires application-level payload size instrumentation.',
    '{"minBytes":1048576,"maxPayloadUtilization":0.10}',
    TRUE
);
