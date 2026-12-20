package io.ghostload.controlplane.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.ghostload.contracts.v1.ComputationState;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.contracts.v1.LifecycleEventV1;
import io.ghostload.contracts.v1.LineageEdgeType;
import io.ghostload.contracts.v1.LineageNodeType;
import io.ghostload.contracts.v1.TelemetrySpanV1;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.LineageEdgeEntity;
import io.ghostload.controlplane.domain.LineageNodeEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.LifecycleEventRepository;
import io.ghostload.controlplane.repository.LineageEdgeRepository;
import io.ghostload.controlplane.repository.LineageNodeRepository;
import io.ghostload.controlplane.repository.TelemetrySpanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Event-driven Computation Lineage Engine.
 * Correlates OTLP spans and GHOSTLOAD semantic lifecycle events into a directed computation graph,
 * handling out-of-order arrivals, duplicate deliveries, and missing spans deterministically.
 */
@Service
public class ComputationLineageEngine {

    private final ComputationRepository computationRepository;
    private final LifecycleEventRepository lifecycleEventRepository;
    private final TelemetrySpanRepository spanRepository;
    private final LineageNodeRepository nodeRepository;
    private final LineageEdgeRepository edgeRepository;
    private final AttributeRedactor redactor;
    private final ObjectMapper objectMapper;
    private final WasteDetectionEngine detectionEngine;
    private final ConcurrentHashMap<String, Object> computationLocks = new ConcurrentHashMap<>();

    public ComputationLineageEngine(ComputationRepository computationRepository,
                                    LifecycleEventRepository lifecycleEventRepository,
                                    TelemetrySpanRepository spanRepository,
                                    LineageNodeRepository nodeRepository,
                                    LineageEdgeRepository edgeRepository,
                                    AttributeRedactor redactor,
                                    ObjectMapper objectMapper,
                                    WasteDetectionEngine detectionEngine) {
        this.computationRepository = computationRepository;
        this.lifecycleEventRepository = lifecycleEventRepository;
        this.spanRepository = spanRepository;
        this.nodeRepository = nodeRepository;
        this.edgeRepository = edgeRepository;
        this.redactor = redactor;
        this.objectMapper = objectMapper;
        this.detectionEngine = detectionEngine;
    }

    @Transactional
    public boolean processLifecycleEvent(IngestionPrincipal principal, LifecycleEventV1 event) {
        String lockKey = principal.environmentId() + ":" + event.operationId();
        Object lock = computationLocks.computeIfAbsent(lockKey, k -> new Object());
        synchronized (lock) {
            return processLifecycleEventLocked(principal, event);
        }
    }

    private boolean processLifecycleEventLocked(IngestionPrincipal principal, LifecycleEventV1 event) {
        if (lifecycleEventRepository.existsByOrganizationIdAndEventId(principal.organizationId(), event.eventId())) {
            return false; // Idempotent deduplication
        }

        Instant now = Instant.now();
        Instant ts = event.eventTimestamp() != null ? event.eventTimestamp() : now;

        ComputationEntity comp = getOrCreateComputation(
                principal, event.operationId(), event.traceId(), event.spanId(),
                event.serviceName(), event.operationName(), ts, now
        );

        LifecycleEventEntity entity = new LifecycleEventEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setOrganizationId(principal.organizationId());
        entity.setEnvironmentId(principal.environmentId());
        entity.setComputationId(comp.getId());
        entity.setEventId(event.eventId());
        entity.setEventType(event.eventType());
        entity.setEventTimestamp(ts);
        entity.setIngestedAt(now);
        entity.setServiceName(event.serviceName());
        entity.setOperationId(event.operationId());
        entity.setOperationName(event.operationName());
        entity.setTraceId(event.traceId());
        entity.setSpanId(event.spanId());
        entity.setParentSpanId(event.parentSpanId());
        entity.setResultId(event.resultId());
        entity.setConsumerId(event.consumerId());
        entity.setJobId(event.jobId());
        entity.setMessageId(event.messageId());
        entity.setCancellationReason(event.cancellationReason());
        entity.setMandatorySideEffect(event.mandatorySideEffect());
        entity.setDurationMs(event.durationMs());
        entity.setCpuTimeMs(event.cpuTimeMs());
        entity.setAttributesJson(serializeAttrs(event.attributes()));
        lifecycleEventRepository.save(entity);

        applyLifecycleEventToComputationAndGraph(principal, comp, event, ts, now);
        computationRepository.save(comp);

        // Attach any previously arrived spans sharing this traceId
        if (comp.getTraceId() != null) {
            List<TelemetrySpanEntity> traceSpans = spanRepository
                    .findByEnvironmentIdAndTraceIdOrderByStartTimeAsc(principal.environmentId(), comp.getTraceId());
            for (TelemetrySpanEntity span : traceSpans) {
                if (span.getComputationId() == null) {
                    span.setComputationId(comp.getId());
                    spanRepository.save(span);
                    addSpanToGraph(principal, comp, span);
                }
            }
        }

        updateTelemetryCompleteness(comp);
        computationRepository.save(comp);

        detectionEngine.evaluate(comp);
        return true;
    }

    @Transactional
    public boolean processTelemetrySpan(IngestionPrincipal principal, TelemetrySpanV1 span) {
        String opId = (span.operationId() != null && !span.operationId().isBlank())
                ? span.operationId()
                : "trace:" + span.traceId();
        String lockKey = principal.environmentId() + ":" + opId;
        Object lock = computationLocks.computeIfAbsent(lockKey, k -> new Object());
        synchronized (lock) {
            return processTelemetrySpanLocked(principal, span, opId);
        }
    }

    private boolean processTelemetrySpanLocked(IngestionPrincipal principal, TelemetrySpanV1 span, String opId) {
        if (spanRepository.existsByEnvironmentIdAndTraceIdAndSpanId(
                principal.environmentId(), span.traceId(), span.spanId())) {
            return false; // Idempotent deduplication
        }

        Instant now = Instant.now();

        ComputationEntity comp = computationRepository
                .findByEnvironmentIdAndOperationId(principal.environmentId(), opId)
                .or(() -> computationRepository.findFirstByEnvironmentIdAndTraceIdOrderByCreatedAtAsc(
                        principal.environmentId(), span.traceId()))
                .orElseGet(() -> getOrCreateComputation(
                        principal, opId, span.traceId(), span.spanId(),
                        span.serviceName(), span.spanName(), span.startTime(), now));

        if (comp.getTraceId() == null) {
            comp.setTraceId(span.traceId());
        }
        if (comp.getStartedAt() == null || span.startTime().isBefore(comp.getStartedAt())) {
            comp.setStartedAt(span.startTime());
        }
        if (comp.getCompletedAt() == null || span.endTime().isAfter(comp.getCompletedAt())) {
            comp.setCompletedAt(span.endTime());
        }
        recomputeDurations(comp);
        comp.setUpdatedAt(now);

        TelemetrySpanEntity entity = new TelemetrySpanEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setOrganizationId(principal.organizationId());
        entity.setEnvironmentId(principal.environmentId());
        entity.setComputationId(comp.getId());
        entity.setTraceId(span.traceId());
        entity.setSpanId(span.spanId());
        entity.setParentSpanId(span.parentSpanId());
        entity.setOperationId(opId);
        entity.setServiceName(span.serviceName());
        entity.setSpanName(span.spanName());
        entity.setSpanKind(span.spanKind() != null ? span.spanKind() : "INTERNAL");
        entity.setStatusCode(span.statusCode() != null ? span.statusCode() : "UNSET");
        entity.setStatusMessage(span.statusMessage());
        entity.setStartTime(span.startTime());
        entity.setEndTime(span.endTime());
        entity.setDurationMs(Math.max(0L, span.durationMs()));
        entity.setAttributesJson(serializeAttrs(span.attributes()));
        entity.setIngestedAt(now);
        spanRepository.save(entity);

        addSpanToGraph(principal, comp, entity);
        updateTelemetryCompleteness(comp);
        computationRepository.save(comp);

        detectionEngine.evaluate(comp);
        return true;
    }

    private ComputationEntity getOrCreateComputation(IngestionPrincipal principal, String operationId,
                                                     String traceId, String spanId, String serviceName,
                                                     String operationName, Instant eventTs, Instant now) {
        return computationRepository.findByEnvironmentIdAndOperationId(principal.environmentId(), operationId)
                .map(existing -> {
                    if (existing.getTraceId() == null && traceId != null) existing.setTraceId(traceId);
                    if (existing.getRootSpanId() == null && spanId != null) existing.setRootSpanId(spanId);
                    if (operationName != null && !operationName.isBlank()
                            && ("unknown-operation".equals(existing.getOperationName()) || existing.getOperationName().startsWith("trace:"))) {
                        existing.setOperationName(operationName);
                    }
                    existing.setUpdatedAt(now);
                    return existing;
                })
                .orElseGet(() -> {
                    ComputationEntity c = new ComputationEntity();
                    c.setId(UUID.randomUUID().toString());
                    c.setOrganizationId(principal.organizationId());
                    c.setProjectId(principal.projectId());
                    c.setEnvironmentId(principal.environmentId());
                    c.setOperationId(operationId);
                    c.setTraceId(traceId);
                    c.setRootSpanId(spanId);
                    c.setServiceName(serviceName != null ? serviceName : "unknown-service");
                    c.setOperationName(operationName != null && !operationName.isBlank() ? operationName : "unknown-operation");
                    c.setLifecycleState(ComputationState.CREATED);
                    c.setStartedAt(eventTs);
                    c.setCreatedAt(now);
                    c.setUpdatedAt(now);
                    return computationRepository.save(c);
                });
    }

    private void applyLifecycleEventToComputationAndGraph(IngestionPrincipal principal, ComputationEntity comp,
                                                          LifecycleEventV1 event, Instant ts, Instant now) {
        String opNodeKey = "op:" + comp.getOperationId();
        String clientNodeKey = "client:" + comp.getOperationId();

        upsertNode(principal, comp, clientNodeKey, LineageNodeType.CLIENT_REQUEST,
                "Client Caller", "external-client",
                comp.getCancelledAt() != null ? "CANCELLED" : "ACTIVE", null, comp.getStartedAt());

        upsertNode(principal, comp, opNodeKey, LineageNodeType.SERVICE_OPERATION,
                comp.getOperationName(), comp.getServiceName(),
                comp.getLifecycleState().name(),
                serializeAttrs(event.attributes()), ts);

        upsertEdge(principal, comp, clientNodeKey, opNodeKey, LineageEdgeType.TRIGGERED, "invoked", comp.getStartedAt());

        if (Boolean.TRUE.equals(event.mandatorySideEffect())) {
            comp.setMandatorySideEffect(true);
        }

        if (event.cpuTimeMs() != null && event.cpuTimeMs() >= 0) {
            long currentCpu = comp.getMeasuredCpuMs() != null ? comp.getMeasuredCpuMs() : 0L;
            if (event.eventType() == LifecycleEventType.OPERATION_COMPLETED) {
                comp.setMeasuredCpuMs(Math.max(currentCpu, event.cpuTimeMs()));
            } else if (event.eventType() == LifecycleEventType.OPERATION_CANCELLED) {
                // Capture CPU before cancellation so post-cancel CPU can be computed accurately when completed arrives
                if (comp.getMeasuredCpuMs() != null && comp.getMeasuredCpuMs() > event.cpuTimeMs()) {
                    comp.setPostCancelCpuMs(comp.getMeasuredCpuMs() - event.cpuTimeMs());
                }
            }
        }

        switch (event.eventType()) {
            case OPERATION_STARTED -> {
                if (comp.getStartedAt() == null || ts.isBefore(comp.getStartedAt())) {
                    comp.setStartedAt(ts);
                }
                if (comp.getLifecycleState() == ComputationState.CREATED) {
                    comp.setLifecycleState(ComputationState.RUNNING);
                }
            }
            case OPERATION_CANCELLED -> {
                if (comp.getCancelledAt() == null || ts.isBefore(comp.getCancelledAt())) {
                    comp.setCancelledAt(ts);
                }
                if (event.cancellationReason() != null) {
                    comp.setCancellationReason(event.cancellationReason());
                }
                if (!comp.isConsumed() && !comp.isDiscarded()) {
                    comp.setLifecycleState(ComputationState.CANCELLED);
                }
                upsertNode(principal, comp, clientNodeKey, LineageNodeType.CLIENT_REQUEST,
                        "Client Caller (" + (event.cancellationReason() != null ? event.cancellationReason() : "CANCELLED") + ")",
                        "external-client", "CANCELLED", null, ts);
                upsertEdge(principal, comp, clientNodeKey, opNodeKey, LineageEdgeType.CANCELLED,
                        event.cancellationReason() != null ? event.cancellationReason() : "cancelled", ts);
            }
            case OPERATION_COMPLETED -> {
                if (comp.getCompletedAt() == null || ts.isAfter(comp.getCompletedAt())) {
                    comp.setCompletedAt(ts);
                }
                if (event.durationMs() != null && event.durationMs() > 0) {
                    comp.setDurationMs(event.durationMs());
                }
                if (!comp.isConsumed() && !comp.isDiscarded() && comp.getCancelledAt() == null) {
                    comp.setLifecycleState(ComputationState.UNVERIFIED);
                }
            }
            case RESULT_REGISTERED -> {
                String resKey = "res:" + (event.resultId() != null ? event.resultId() : comp.getOperationId());
                upsertNode(principal, comp, resKey, LineageNodeType.GENERATED_RESULT,
                        "Result " + (event.resultId() != null ? event.resultId() : "primary"),
                        comp.getServiceName(), "PRODUCED", null, ts);
                upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.PRODUCED, "produced", ts);
            }
            case RESULT_CONSUMED -> {
                comp.setConsumed(true);
                comp.setConsumedAt(ts);
                comp.setLifecycleState(ComputationState.CONSUMED);
                String resKey = "res:" + (event.resultId() != null ? event.resultId() : comp.getOperationId());
                String consKey = "consumer:" + (event.consumerId() != null ? event.consumerId() : "primary-client");
                upsertNode(principal, comp, resKey, LineageNodeType.GENERATED_RESULT,
                        "Result " + (event.resultId() != null ? event.resultId() : "primary"),
                        comp.getServiceName(), "CONSUMED", null, ts);
                upsertNode(principal, comp, consKey, LineageNodeType.RESULT_CONSUMER,
                        "Consumer " + (event.consumerId() != null ? event.consumerId() : "client"),
                        "consumer", "CONSUMED", null, ts);
                upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.PRODUCED, "produced", ts);
                upsertEdge(principal, comp, resKey, consKey, LineageEdgeType.CONSUMED, "consumed", ts);
            }
            case RESULT_DISCARDED -> {
                comp.setDiscarded(true);
                comp.setDiscardedAt(ts);
                if (!comp.isConsumed()) {
                    comp.setLifecycleState(ComputationState.DISCARDED);
                }
                String resKey = "res:" + (event.resultId() != null ? event.resultId() : comp.getOperationId());
                upsertNode(principal, comp, resKey, LineageNodeType.GENERATED_RESULT,
                        "Result " + (event.resultId() != null ? event.resultId() : "primary"),
                        comp.getServiceName(), "DISCARDED", null, ts);
                upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.PRODUCED, "produced", ts);
                upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.DISCARDED,
                        event.cancellationReason() != null ? event.cancellationReason() : "discarded", ts);
            }
            case OUTCOME_ACHIEVED -> {
                comp.setOutcomeAchieved(true);
                String outKey = "outcome:" + (event.resultId() != null ? event.resultId() : comp.getOperationId());
                upsertNode(principal, comp, outKey, LineageNodeType.BUSINESS_OUTCOME,
                        "Business Outcome Achieved", comp.getServiceName(), "COMPLETED", null, ts);
                upsertEdge(principal, comp, opNodeKey, outKey, LineageEdgeType.COMPLETED, "outcome achieved", ts);
            }
            case DEPENDENCY_REGISTERED -> {
                String depKey = "dep:" + (event.resourceId() != null ? event.resourceId() : UUID.randomUUID());
                upsertNode(principal, comp, depKey, LineageNodeType.EXTERNAL_API_CALL,
                        "Dependency " + event.resourceId(), event.serviceName(), "CALLED", null, ts);
                upsertEdge(principal, comp, opNodeKey, depKey, LineageEdgeType.DEPENDS_ON, "depends on", ts);
            }
            case BACKGROUND_JOB_REGISTERED -> {
                String jobKey = "job:" + (event.jobId() != null ? event.jobId() : UUID.randomUUID());
                upsertNode(principal, comp, jobKey, LineageNodeType.BACKGROUND_JOB,
                        "Job " + event.jobId(), event.serviceName(), "SCHEDULED", null, ts);
                upsertEdge(principal, comp, opNodeKey, jobKey, LineageEdgeType.TRIGGERED, "scheduled", ts);
            }
            case BACKGROUND_JOB_INVALIDATED -> {
                String jobKey = "job:" + (event.jobId() != null ? event.jobId() : comp.getOperationId());
                upsertNode(principal, comp, jobKey, LineageNodeType.BACKGROUND_JOB,
                        "Job " + event.jobId(), event.serviceName(), "INVALIDATED", null, ts);
                upsertEdge(principal, comp, opNodeKey, jobKey, LineageEdgeType.INVALIDATED, "invalidated", ts);
            }
            case CACHE_ACCESSED -> {
                String cacheKey = "cache:" + (event.resourceId() != null ? event.resourceId() : "cache");
                upsertNode(principal, comp, cacheKey, LineageNodeType.CACHE_OPERATION,
                        "Cache " + event.resourceId(), event.serviceName(), "ACCESSED", null, ts);
                upsertEdge(principal, comp, opNodeKey, cacheKey, LineageEdgeType.CALLED, "cache access", ts);
            }
        }

        recomputeDurations(comp);
        computePostCancelCpu(comp);
        comp.setUpdatedAt(now);

        // Refresh main operation node status
        upsertNode(principal, comp, opNodeKey, LineageNodeType.SERVICE_OPERATION,
                comp.getOperationName(), comp.getServiceName(), comp.getLifecycleState().name(), null, ts);
    }

    private void addSpanToGraph(IngestionPrincipal principal, ComputationEntity comp, TelemetrySpanEntity span) {
        String spanNodeKey = "span:" + span.getSpanId();
        LineageNodeType type = inferSpanNodeType(span);
        upsertNode(principal, comp, spanNodeKey, type,
                span.getSpanName() + " (" + span.getDurationMs() + "ms)",
                span.getServiceName(), span.getStatusCode(), span.getAttributesJson(), span.getStartTime());

        String parentKey = (span.getParentSpanId() != null && !span.getParentSpanId().isBlank())
                ? "span:" + span.getParentSpanId()
                : "op:" + comp.getOperationId();
        if (!parentKey.equals(spanNodeKey)) {
            if (nodeRepository.findByComputationIdAndNodeKey(comp.getId(), parentKey).isEmpty()) {
                upsertNode(principal, comp, "op:" + comp.getOperationId(), LineageNodeType.SERVICE_OPERATION,
                        comp.getOperationName(), comp.getServiceName(), comp.getLifecycleState().name(), null, comp.getStartedAt());
                parentKey = "op:" + comp.getOperationId();
            }
            upsertEdge(principal, comp, parentKey, spanNodeKey, LineageEdgeType.CALLED,
                    span.getDurationMs() + "ms", span.getStartTime());
        }
    }

    private LineageNodeType inferSpanNodeType(TelemetrySpanEntity span) {
        String name = span.getSpanName().toLowerCase();
        String attrs = span.getAttributesJson() != null ? span.getAttributesJson().toLowerCase() : "";
        if (attrs.contains("db.system") || name.contains("select ") || name.contains("sql") || name.contains("query")) {
            return LineageNodeType.DATABASE_QUERY;
        }
        if (name.contains("redis") || name.contains("cache")) {
            return LineageNodeType.CACHE_OPERATION;
        }
        if ("SERVER".equalsIgnoreCase(span.getSpanKind())) {
            return LineageNodeType.API_REQUEST;
        }
        if ("CLIENT".equalsIgnoreCase(span.getSpanKind())) {
            return LineageNodeType.EXTERNAL_API_CALL;
        }
        return LineageNodeType.COMPUTATION;
    }

    private void recomputeDurations(ComputationEntity comp) {
        if (comp.getStartedAt() != null && comp.getCompletedAt() != null) {
            long wallMs = Math.max(0L, Duration.between(comp.getStartedAt(), comp.getCompletedAt()).toMillis());
            if (comp.getDurationMs() == null || wallMs > comp.getDurationMs()) {
                comp.setDurationMs(wallMs);
            }
        }
        if (comp.getCancelledAt() != null && comp.getCompletedAt() != null) {
            long postCancel = Duration.between(comp.getCancelledAt(), comp.getCompletedAt()).toMillis();
            comp.setPostCancelDurationMs(Math.max(0L, postCancel));
        }
    }

    private void computePostCancelCpu(ComputationEntity comp) {
        if (comp.getCancelledAt() == null || comp.getCompletedAt() == null) return;
        List<LifecycleEventEntity> events = lifecycleEventRepository
                .findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(comp.getId(), comp.getOrganizationId());
        Long cancelCpu = null;
        Long completeCpu = null;
        for (LifecycleEventEntity e : events) {
            if (e.getEventType() == LifecycleEventType.OPERATION_CANCELLED && e.getCpuTimeMs() != null) {
                cancelCpu = e.getCpuTimeMs();
            }
            if (e.getEventType() == LifecycleEventType.OPERATION_COMPLETED && e.getCpuTimeMs() != null) {
                completeCpu = e.getCpuTimeMs();
            }
        }
        if (cancelCpu != null && completeCpu != null && completeCpu >= cancelCpu) {
            comp.setPostCancelCpuMs(completeCpu - cancelCpu);
        }
    }

    private void updateTelemetryCompleteness(ComputationEntity comp) {
        boolean hasLifecycle = !lifecycleEventRepository
                .findByComputationIdAndOrganizationIdOrderByEventTimestampAsc(comp.getId(), comp.getOrganizationId()).isEmpty();
        boolean hasSpans = !spanRepository
                .findByComputationIdAndOrganizationIdOrderByStartTimeAsc(comp.getId(), comp.getOrganizationId()).isEmpty();
        if (hasLifecycle && hasSpans && comp.getStartedAt() != null && comp.getCompletedAt() != null) {
            comp.setTelemetryCompleteness("COMPLETE");
        } else if (hasLifecycle || hasSpans) {
            comp.setTelemetryCompleteness("PARTIAL");
        } else {
            comp.setTelemetryCompleteness("MINIMAL");
        }
    }

    private void upsertNode(IngestionPrincipal principal, ComputationEntity comp, String nodeKey,
                            LineageNodeType nodeType, String label, String serviceName, String status,
                            String metadataJson, Instant ts) {
        LineageNodeEntity node = nodeRepository.findByComputationIdAndNodeKey(comp.getId(), nodeKey)
                .orElseGet(() -> {
                    LineageNodeEntity n = new LineageNodeEntity();
                    n.setId(UUID.randomUUID().toString());
                    n.setOrganizationId(principal.organizationId());
                    n.setEnvironmentId(principal.environmentId());
                    n.setComputationId(comp.getId());
                    n.setNodeKey(nodeKey);
                    return n;
                });
        node.setNodeType(nodeType);
        node.setLabel(label != null ? label : nodeKey);
        node.setServiceName(serviceName);
        node.setStatus(status != null ? status : "UNKNOWN");
        if (metadataJson != null) node.setMetadataJson(metadataJson);
        if (ts != null) node.setEventTimestamp(ts);
        nodeRepository.save(node);
    }

    private void upsertEdge(IngestionPrincipal principal, ComputationEntity comp, String sourceKey,
                            String targetKey, LineageEdgeType edgeType, String label, Instant ts) {
        if (edgeRepository.existsByComputationIdAndSourceNodeKeyAndTargetNodeKeyAndEdgeType(
                comp.getId(), sourceKey, targetKey, edgeType)) {
            return;
        }
        LineageEdgeEntity edge = new LineageEdgeEntity();
        edge.setId(UUID.randomUUID().toString());
        edge.setOrganizationId(principal.organizationId());
        edge.setEnvironmentId(principal.environmentId());
        edge.setComputationId(comp.getId());
        edge.setSourceNodeKey(sourceKey);
        edge.setTargetNodeKey(targetKey);
        edge.setEdgeType(edgeType);
        edge.setLabel(label);
        edge.setEventTimestamp(ts != null ? ts : Instant.now());
        edgeRepository.save(edge);
    }

    private String serializeAttrs(Map<String, String> attrs) {
        if (attrs == null || attrs.isEmpty()) return null;
        try {
            return objectMapper.writeValueAsString(redactor.redact(attrs));
        } catch (Exception e) {
            return "{}";
        }
    }
}
