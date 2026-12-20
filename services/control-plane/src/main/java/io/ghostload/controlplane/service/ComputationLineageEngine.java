package io.ghostload.controlplane.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.ghostload.contracts.v1.ComputationState;
import io.ghostload.contracts.v1.LifecycleEventType;
import io.ghostload.contracts.v1.LifecycleEventV1;
import io.ghostload.contracts.v1.LineageEdgeType;
import io.ghostload.contracts.v1.LineageNodeType;
import io.ghostload.contracts.v1.TelemetrySpanV1;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.domain.BackgroundJobEntity;
import io.ghostload.controlplane.domain.CacheEntryEntity;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.ComputationResultEntity;
import io.ghostload.controlplane.domain.LifecycleEventEntity;
import io.ghostload.controlplane.domain.LineageEdgeEntity;
import io.ghostload.controlplane.domain.LineageNodeEntity;
import io.ghostload.controlplane.domain.QueryExecutionEntity;
import io.ghostload.controlplane.domain.TelemetrySpanEntity;
import io.ghostload.controlplane.repository.BackgroundJobRepository;
import io.ghostload.controlplane.repository.CacheEntryRepository;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.ComputationResultRepository;
import io.ghostload.controlplane.repository.LifecycleEventRepository;
import io.ghostload.controlplane.repository.LineageEdgeRepository;
import io.ghostload.controlplane.repository.LineageNodeRepository;
import io.ghostload.controlplane.repository.QueryExecutionRepository;
import io.ghostload.controlplane.repository.TelemetrySpanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Event-driven Computation Lineage Engine (Phase 3).
 * Correlates OTLP spans and GHOSTLOAD semantic lifecycle events into directed computation graphs,
 * including multi-consumer result tracking, asynchronous message/job correlation, cache residency,
 * database query tracking, retries, and idempotent out-of-order convergence.
 */
@Service
public class ComputationLineageEngine {

    private final ComputationRepository computationRepository;
    private final ComputationResultRepository resultRepository;
    private final BackgroundJobRepository jobRepository;
    private final CacheEntryRepository cacheRepository;
    private final QueryExecutionRepository queryRepository;
    private final LifecycleEventRepository lifecycleEventRepository;
    private final TelemetrySpanRepository spanRepository;
    private final LineageNodeRepository nodeRepository;
    private final LineageEdgeRepository edgeRepository;
    private final AttributeRedactor redactor;
    private final ObjectMapper objectMapper;
    private final WasteDetectionEngine detectionEngine;
    private final ConcurrentHashMap<String, Object> computationLocks = new ConcurrentHashMap<>();

    public ComputationLineageEngine(ComputationRepository computationRepository,
                                    ComputationResultRepository resultRepository,
                                    BackgroundJobRepository jobRepository,
                                    CacheEntryRepository cacheRepository,
                                    QueryExecutionRepository queryRepository,
                                    LifecycleEventRepository lifecycleEventRepository,
                                    TelemetrySpanRepository spanRepository,
                                    LineageNodeRepository nodeRepository,
                                    LineageEdgeRepository edgeRepository,
                                    AttributeRedactor redactor,
                                    ObjectMapper objectMapper,
                                    WasteDetectionEngine detectionEngine) {
        this.computationRepository = computationRepository;
        this.resultRepository = resultRepository;
        this.jobRepository = jobRepository;
        this.cacheRepository = cacheRepository;
        this.queryRepository = queryRepository;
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
            return false;
        }

        Instant now = Instant.now();

        ComputationEntity comp = computationRepository
                .findByEnvironmentIdAndOperationId(principal.environmentId(), opId)
                .or(() -> computationRepository.findFirstByEnvironmentIdAndTraceIdOrderByCreatedAtAsc(
                        principal.environmentId(), span.traceId()))
                .orElseGet(() -> getOrCreateComputation(
                        principal, opId, span.traceId(), span.spanId(),
                        span.serviceName(), span.spanName(), span.startTime(), now));

        if (comp.getTraceId() == null) comp.setTraceId(span.traceId());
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

        if (Boolean.TRUE.equals(event.mandatorySideEffect())) comp.setMandatorySideEffect(true);
        if (event.equivalenceKey() != null && !event.equivalenceKey().isBlank()) comp.setEquivalenceKey(event.equivalenceKey());
        if (event.dataVersion() != null && !event.dataVersion().isBlank()) comp.setDataVersion(event.dataVersion());
        if (event.idempotencyKey() != null && !event.idempotencyKey().isBlank()) comp.setIdempotencyKey(event.idempotencyKey());
        if (event.retryAttempt() != null && event.retryAttempt() > comp.getRetryAttempt()) comp.setRetryAttempt(event.retryAttempt());
        if (event.messageId() != null && !event.messageId().isBlank()) comp.setMessageId(event.messageId());
        if (event.jobId() != null && !event.jobId().isBlank()) comp.setJobId(event.jobId());
        if (event.allocatedBytes() != null && event.allocatedBytes() > 0) {
            long prev = comp.getAllocatedBytes() != null ? comp.getAllocatedBytes() : 0L;
            comp.setAllocatedBytes(Math.max(prev, event.allocatedBytes()));
        }
        if (event.attributes() != null && "true".equalsIgnoreCase(event.attributes().get("scheduled.task"))) {
            comp.setScheduledTask(true);
        }

        if (event.cpuTimeMs() != null && event.cpuTimeMs() >= 0) {
            long currentCpu = comp.getMeasuredCpuMs() != null ? comp.getMeasuredCpuMs() : 0L;
            if (event.eventType() == LifecycleEventType.OPERATION_COMPLETED
                    || event.eventType() == LifecycleEventType.BACKGROUND_JOB_COMPLETED) {
                comp.setMeasuredCpuMs(Math.max(currentCpu, event.cpuTimeMs()));
            }
        }

        switch (event.eventType()) {
            case OPERATION_STARTED -> {
                if (comp.getStartedAt() == null || ts.isBefore(comp.getStartedAt())) comp.setStartedAt(ts);
                if (comp.getLifecycleState() == ComputationState.CREATED) comp.setLifecycleState(ComputationState.RUNNING);
            }
            case OPERATION_CANCELLED -> {
                if (comp.getCancelledAt() == null || ts.isBefore(comp.getCancelledAt())) comp.setCancelledAt(ts);
                if (event.cancellationReason() != null) comp.setCancellationReason(event.cancellationReason());
                if (!comp.isConsumed() && !comp.isDiscarded()) comp.setLifecycleState(ComputationState.CANCELLED);
                upsertNode(principal, comp, clientNodeKey, LineageNodeType.CLIENT_REQUEST,
                        "Client Caller (" + (event.cancellationReason() != null ? event.cancellationReason() : "CANCELLED") + ")",
                        "external-client", "CANCELLED", null, ts);
                upsertEdge(principal, comp, clientNodeKey, opNodeKey, LineageEdgeType.CANCELLED,
                        event.cancellationReason() != null ? event.cancellationReason() : "cancelled", ts);
            }
            case INPUT_INVALIDATED -> {
                if (comp.getInvalidatedAt() == null || ts.isBefore(comp.getInvalidatedAt())) comp.setInvalidatedAt(ts);
                if (event.cancellationReason() != null) comp.setCancellationReason(event.cancellationReason());
                if (!comp.isConsumed()) comp.setLifecycleState(ComputationState.INVALIDATED);
                String invKey = "inv:" + comp.getOperationId();
                upsertNode(principal, comp, invKey, LineageNodeType.COMPUTATION,
                        "Input Invalidated (" + (event.cancellationReason() != null ? event.cancellationReason() : "STALE_INPUT") + ")",
                        event.serviceName(), "INVALIDATED", null, ts);
                upsertEdge(principal, comp, invKey, opNodeKey, LineageEdgeType.INVALIDATED,
                        event.cancellationReason() != null ? event.cancellationReason() : "input invalidated", ts);
            }
            case OPERATION_RETRIED -> {
                int attempt = event.retryAttempt() != null ? event.retryAttempt() : (comp.getRetryAttempt() + 1);
                comp.setRetryAttempt(Math.max(comp.getRetryAttempt(), attempt));
                String retryKey = "retry:" + comp.getOperationId() + ":" + attempt;
                upsertNode(principal, comp, retryKey, LineageNodeType.COMPUTATION,
                        "Retry Attempt #" + attempt, comp.getServiceName(), "RETRIED", null, ts);
                upsertEdge(principal, comp, opNodeKey, retryKey, LineageEdgeType.RETRIED,
                        event.cancellationReason() != null ? event.cancellationReason() : "attempt " + attempt, ts);
            }
            case OPERATION_COMPLETED -> {
                if (comp.getCompletedAt() == null || ts.isAfter(comp.getCompletedAt())) comp.setCompletedAt(ts);
                if (event.durationMs() != null && event.durationMs() > 0) comp.setDurationMs(event.durationMs());
                if (!comp.isConsumed() && !comp.isDiscarded() && comp.getCancelledAt() == null
                        && comp.getLifecycleState() != ComputationState.PARTIALLY_CONSUMED) {
                    comp.setLifecycleState(ComputationState.UNVERIFIED);
                }
            }
            case RESULT_REGISTERED -> handleResultRegistered(principal, comp, opNodeKey, event, ts);
            case RESULT_CONSUMED -> handleResultConsumed(principal, comp, opNodeKey, event, ts);
            case RESULT_DISCARDED -> handleResultDiscarded(principal, comp, opNodeKey, event, ts);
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
            case BACKGROUND_JOB_REGISTERED, BACKGROUND_JOB_STARTED, BACKGROUND_JOB_COMPLETED, BACKGROUND_JOB_INVALIDATED ->
                    handleBackgroundJobEvent(principal, comp, opNodeKey, event, ts, now);
            case MESSAGE_PUBLISHED -> {
                String msgId = event.messageId() != null ? event.messageId() : UUID.randomUUID().toString();
                String msgKey = "msg:" + msgId;
                upsertNode(principal, comp, msgKey, LineageNodeType.MESSAGE,
                        "Message " + msgId + (event.resourceId() != null ? " [" + event.resourceId() + "]" : ""),
                        event.serviceName(), "PUBLISHED", null, ts);
                upsertEdge(principal, comp, opNodeKey, msgKey, LineageEdgeType.PRODUCED, "published", ts);
            }
            case MESSAGE_CONSUMED -> {
                String msgId = event.messageId() != null ? event.messageId() : "unknown-msg";
                String msgKey = "msg:" + msgId;
                upsertNode(principal, comp, msgKey, LineageNodeType.MESSAGE,
                        "Message " + msgId + (event.resourceId() != null ? " [" + event.resourceId() + "]" : ""),
                        event.serviceName(), "CONSUMED", null, ts);
                upsertEdge(principal, comp, msgKey, opNodeKey, LineageEdgeType.TRIGGERED, "consumed async", ts);
                computationRepository.findFirstByEnvironmentIdAndMessageIdOrderByCreatedAtAsc(principal.environmentId(), msgId)
                        .filter(producer -> !producer.getId().equals(comp.getId()))
                        .ifPresent(producer -> {
                            comp.setParentComputationId(producer.getId());
                            upsertEdge(principal, producer, "op:" + producer.getOperationId(), msgKey,
                                    LineageEdgeType.PRODUCED, "published", ts);
                        });
            }
            case CACHE_INSERTED, CACHE_ACCESSED, CACHE_EXPIRED ->
                    handleCacheEvent(principal, comp, opNodeKey, event, ts);
            case QUERY_EXECUTED -> handleQueryExecuted(principal, comp, opNodeKey, event, ts);
        }

        recomputeDurations(comp);
        computePostCancelCpu(comp);
        comp.setUpdatedAt(now);

        upsertNode(principal, comp, opNodeKey, LineageNodeType.SERVICE_OPERATION,
                comp.getOperationName(), comp.getServiceName(), comp.getLifecycleState().name(), null, ts);
    }

    private void handleResultRegistered(IngestionPrincipal principal, ComputationEntity comp,
                                        String opNodeKey, LifecycleEventV1 event, Instant ts) {
        String rid = event.resultId() != null ? event.resultId() : comp.getOperationId();
        int expected = event.expectedConsumers() != null && event.expectedConsumers() > 0 ? event.expectedConsumers() : 1;
        ComputationResultEntity res = resultRepository.findByComputationIdAndResultId(comp.getId(), rid)
                .orElseGet(() -> {
                    ComputationResultEntity r = new ComputationResultEntity();
                    r.setId(UUID.randomUUID().toString());
                    r.setOrganizationId(principal.organizationId());
                    r.setEnvironmentId(principal.environmentId());
                    r.setComputationId(comp.getId());
                    r.setResultId(rid);
                    r.setProducedAt(ts);
                    r.setState("PRODUCED");
                    return r;
                });
        res.setExpectedConsumers(Math.max(res.getExpectedConsumers(), expected));
        resultRepository.save(res);

        String resKey = "res:" + rid;
        upsertNode(principal, comp, resKey, LineageNodeType.GENERATED_RESULT,
                "Result " + rid, comp.getServiceName(), res.getState(), null, ts);
        upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.PRODUCED, "produced", ts);
    }

    private void handleResultConsumed(IngestionPrincipal principal, ComputationEntity comp,
                                      String opNodeKey, LifecycleEventV1 event, Instant ts) {
        String rid = event.resultId() != null ? event.resultId() : comp.getOperationId();
        String cid = event.consumerId() != null ? event.consumerId() : "primary-client";

        ComputationResultEntity res = resultRepository.findByComputationIdAndResultId(comp.getId(), rid)
                .orElseGet(() -> {
                    ComputationResultEntity r = new ComputationResultEntity();
                    r.setId(UUID.randomUUID().toString());
                    r.setOrganizationId(principal.organizationId());
                    r.setEnvironmentId(principal.environmentId());
                    r.setComputationId(comp.getId());
                    r.setResultId(rid);
                    r.setProducedAt(ts);
                    return r;
                });

        Set<String> consumers = parseConsumers(res.getConsumersJson());
        consumers.add(cid);
        res.setConsumerCount(consumers.size());
        res.setConsumersJson(serializeConsumers(consumers));
        if (res.getFirstConsumedAt() == null) res.setFirstConsumedAt(ts);
        res.setState(consumers.size() >= res.getExpectedConsumers() ? "CONSUMED" : "PARTIALLY_CONSUMED");
        resultRepository.save(res);

        comp.setConsumerCount(Math.max(comp.getConsumerCount(), consumers.size()));
        comp.setConsumed(true);
        if (comp.getConsumedAt() == null) comp.setConsumedAt(ts);
        comp.setLifecycleState(consumers.size() >= res.getExpectedConsumers()
                ? ComputationState.CONSUMED : ComputationState.PARTIALLY_CONSUMED);

        String resKey = "res:" + rid;
        String consKey = "consumer:" + cid;
        upsertNode(principal, comp, resKey, LineageNodeType.GENERATED_RESULT,
                "Result " + rid + " (" + consumers.size() + "/" + res.getExpectedConsumers() + ")",
                comp.getServiceName(), res.getState(), null, ts);
        upsertNode(principal, comp, consKey, LineageNodeType.RESULT_CONSUMER,
                "Consumer " + cid, "consumer", "CONSUMED", null, ts);
        upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.PRODUCED, "produced", ts);
        upsertEdge(principal, comp, resKey, consKey, LineageEdgeType.CONSUMED, "consumed", ts);
    }

    private void handleResultDiscarded(IngestionPrincipal principal, ComputationEntity comp,
                                       String opNodeKey, LifecycleEventV1 event, Instant ts) {
        String rid = event.resultId() != null ? event.resultId() : comp.getOperationId();
        ComputationResultEntity res = resultRepository.findByComputationIdAndResultId(comp.getId(), rid)
                .orElseGet(() -> {
                    ComputationResultEntity r = new ComputationResultEntity();
                    r.setId(UUID.randomUUID().toString());
                    r.setOrganizationId(principal.organizationId());
                    r.setEnvironmentId(principal.environmentId());
                    r.setComputationId(comp.getId());
                    r.setResultId(rid);
                    r.setProducedAt(ts);
                    return r;
                });
        if (res.getConsumerCount() == 0) {
            res.setState("DISCARDED");
        }
        res.setDiscardedAt(ts);
        res.setDiscardReason(event.cancellationReason());
        resultRepository.save(res);

        comp.setDiscarded(true);
        comp.setDiscardedAt(ts);
        if (!comp.isConsumed()) comp.setLifecycleState(ComputationState.DISCARDED);

        String resKey = "res:" + rid;
        upsertNode(principal, comp, resKey, LineageNodeType.GENERATED_RESULT,
                "Result " + rid, comp.getServiceName(), "DISCARDED", null, ts);
        upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.PRODUCED, "produced", ts);
        upsertEdge(principal, comp, opNodeKey, resKey, LineageEdgeType.DISCARDED,
                event.cancellationReason() != null ? event.cancellationReason() : "discarded", ts);
    }

    private void handleBackgroundJobEvent(IngestionPrincipal principal, ComputationEntity comp,
                                          String opNodeKey, LifecycleEventV1 event, Instant ts, Instant now) {
        String jid = event.jobId() != null ? event.jobId() : comp.getOperationId();
        BackgroundJobEntity job = jobRepository.findByEnvironmentIdAndJobId(principal.environmentId(), jid)
                .orElseGet(() -> {
                    BackgroundJobEntity j = new BackgroundJobEntity();
                    j.setId(UUID.randomUUID().toString());
                    j.setOrganizationId(principal.organizationId());
                    j.setEnvironmentId(principal.environmentId());
                    j.setJobId(jid);
                    j.setServiceName(event.serviceName());
                    j.setJobName(event.operationName() != null ? event.operationName() : jid);
                    j.setState("SCHEDULED");
                    j.setUpdatedAt(now);
                    return j;
                });

        if (Boolean.TRUE.equals(event.compensationJob())) {
            job.setCompensationOrAudit(true);
        }

        String jobNodeKey = "job:" + jid;
        switch (event.eventType()) {
            case BACKGROUND_JOB_REGISTERED -> {
                job.setOriginComputationId(comp.getId());
                if (job.getScheduledAt() == null) job.setScheduledAt(ts);
                upsertNode(principal, comp, jobNodeKey, LineageNodeType.BACKGROUND_JOB,
                        "Job " + jid, event.serviceName(), job.getState(), null, ts);
                upsertEdge(principal, comp, opNodeKey, jobNodeKey, LineageEdgeType.TRIGGERED, "scheduled", ts);
            }
            case BACKGROUND_JOB_INVALIDATED -> {
                job.setInvalidatedAt(ts);
                job.setInvalidationReason(event.cancellationReason() != null ? event.cancellationReason() : "ORIGIN_CANCELLED");
                if ("SCHEDULED".equals(job.getState())) {
                    job.setState("INVALIDATED");
                } else if (!job.isCompensationOrAudit()) {
                    job.setState("ORPHANED");
                }
                upsertNode(principal, comp, jobNodeKey, LineageNodeType.BACKGROUND_JOB,
                        "Job " + jid, event.serviceName(), job.getState(), null, ts);
                upsertEdge(principal, comp, opNodeKey, jobNodeKey, LineageEdgeType.INVALIDATED,
                        job.getInvalidationReason(), ts);
            }
            case BACKGROUND_JOB_STARTED -> {
                job.setExecutionComputationId(comp.getId());
                job.setStartedAt(ts);
                if (event.operationName() != null) job.setJobName(event.operationName());
                if (job.getOriginComputationId() != null && !job.getOriginComputationId().equals(comp.getId())) {
                    comp.setParentComputationId(job.getOriginComputationId());
                }
                if (job.getInvalidatedAt() != null && !job.isCompensationOrAudit()) {
                    job.setState("ORPHANED");
                } else {
                    job.setState("RUNNING");
                }
                upsertNode(principal, comp, jobNodeKey, LineageNodeType.BACKGROUND_JOB,
                        "Job " + job.getJobName(), event.serviceName(), job.getState(), null, ts);
                upsertEdge(principal, comp, jobNodeKey, opNodeKey, LineageEdgeType.TRIGGERED, "executed", ts);
            }
            case BACKGROUND_JOB_COMPLETED -> {
                job.setExecutionComputationId(comp.getId());
                job.setCompletedAt(ts);
                if (event.durationMs() != null) job.setDurationMs(event.durationMs());
                if (event.cpuTimeMs() != null) job.setCpuTimeMs(event.cpuTimeMs());
                if (job.getInvalidatedAt() != null && !job.isCompensationOrAudit()) {
                    job.setState("ORPHANED");
                } else {
                    job.setState("COMPLETED");
                }
                upsertNode(principal, comp, jobNodeKey, LineageNodeType.BACKGROUND_JOB,
                        "Job " + job.getJobName(), event.serviceName(), job.getState(), null, ts);
                upsertEdge(principal, comp, opNodeKey, jobNodeKey, LineageEdgeType.COMPLETED, job.getState(), ts);
            }
            default -> {}
        }
        job.setUpdatedAt(now);
        jobRepository.save(job);
    }

    private void handleCacheEvent(IngestionPrincipal principal, ComputationEntity comp,
                                  String opNodeKey, LifecycleEventV1 event, Instant ts) {
        String key = event.resourceId() != null ? event.resourceId() : "unknown-cache-key";
        CacheEntryEntity entry = cacheRepository
                .findByEnvironmentIdAndServiceNameAndCacheKey(principal.environmentId(), event.serviceName(), key)
                .orElseGet(() -> {
                    CacheEntryEntity c = new CacheEntryEntity();
                    c.setId(UUID.randomUUID().toString());
                    c.setOrganizationId(principal.organizationId());
                    c.setEnvironmentId(principal.environmentId());
                    c.setComputationId(comp.getId());
                    c.setServiceName(event.serviceName());
                    c.setCacheKey(key);
                    c.setInsertedAt(ts);
                    return c;
                });

        String cacheNodeKey = "cache:" + key;
        switch (event.eventType()) {
            case CACHE_INSERTED -> {
                entry.setComputationId(comp.getId());
                entry.setInsertedAt(ts);
                if (event.cacheSizeBytes() != null) entry.setSizeBytes(event.cacheSizeBytes());
                if (event.cacheTtlMs() != null) entry.setTtlMs(event.cacheTtlMs());
                if (event.durationMs() != null) entry.setFillCostMs(event.durationMs());
                entry.setExpiredUnused(false);
                entry.setExpiredAt(null);
                upsertNode(principal, comp, cacheNodeKey, LineageNodeType.CACHE_OPERATION,
                        "Cache Insert: " + key, event.serviceName(), "CACHED", null, ts);
                upsertEdge(principal, comp, opNodeKey, cacheNodeKey, LineageEdgeType.PRODUCED, "cached", ts);
            }
            case CACHE_ACCESSED -> {
                entry.setAccessCount(entry.getAccessCount() + 1);
                entry.setLastAccessedAt(ts);
                boolean hit = event.attributes() != null && "true".equalsIgnoreCase(event.attributes().get("cache.hit"));
                if (hit) entry.setHitCount(entry.getHitCount() + 1);
                else entry.setMissCount(entry.getMissCount() + 1);
                entry.setExpiredUnused(false);
                upsertNode(principal, comp, cacheNodeKey, LineageNodeType.CACHE_OPERATION,
                        "Cache Access: " + key, event.serviceName(), hit ? "HIT" : "MISS", null, ts);
                upsertEdge(principal, comp, opNodeKey, cacheNodeKey, LineageEdgeType.CONSUMED, hit ? "hit" : "miss", ts);
            }
            case CACHE_EXPIRED -> {
                entry.setExpiredAt(ts);
                entry.setExpiryReason(event.cancellationReason() != null ? event.cancellationReason() : "TTL_EXPIRED");
                entry.setExpiredUnused(entry.getAccessCount() == 0);
                upsertNode(principal, comp, cacheNodeKey, LineageNodeType.CACHE_OPERATION,
                        "Cache Expired: " + key, event.serviceName(),
                        entry.isExpiredUnused() ? "EXPIRED_UNUSED" : "EXPIRED", null, ts);
                upsertEdge(principal, comp, opNodeKey, cacheNodeKey, LineageEdgeType.EXPIRED,
                        entry.isExpiredUnused() ? "expired unused" : "expired", ts);
            }
            default -> {}
        }
        cacheRepository.save(entry);
    }

    private void handleQueryExecuted(IngestionPrincipal principal, ComputationEntity comp,
                                     String opNodeKey, LifecycleEventV1 event, Instant ts) {
        String fp = event.queryFingerprint() != null && !event.queryFingerprint().isBlank()
                ? event.queryFingerprint()
                : (event.resourceId() != null ? event.resourceId() : "SQL_QUERY");

        QueryExecutionEntity q = new QueryExecutionEntity();
        q.setId(UUID.randomUUID().toString());
        q.setOrganizationId(principal.organizationId());
        q.setEnvironmentId(principal.environmentId());
        q.setComputationId(comp.getId());
        q.setServiceName(event.serviceName());
        q.setQueryFingerprint(fp);
        q.setExecutionTimeMs(event.durationMs() != null ? event.durationMs() : 0L);
        q.setRowsReturned(event.rowsReturned() != null ? event.rowsReturned() : 0);
        q.setRowsUsed(event.rowsUsed() != null ? event.rowsUsed() : 0);
        q.setWriteOperation(Boolean.TRUE.equals(event.writeOperation()));
        q.setResultDiscarded(Boolean.TRUE.equals(event.discardedResult()));
        q.setExecutedAt(ts);
        queryRepository.save(q);

        String qNodeKey = "query:" + Math.abs(fp.hashCode());
        upsertNode(principal, comp, qNodeKey, LineageNodeType.DATABASE_QUERY,
                fp.length() > 80 ? fp.substring(0, 80) + "…" : fp,
                event.serviceName(), q.isResultDiscarded() ? "DISCARDED" : "COMPLETED", null, ts);
        upsertEdge(principal, comp, opNodeKey, qNodeKey,
                q.isResultDiscarded() ? LineageEdgeType.DISCARDED : LineageEdgeType.CALLED,
                q.getExecutionTimeMs() + "ms (" + q.getRowsUsed() + "/" + q.getRowsReturned() + " rows)", ts);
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
        if ("SERVER".equalsIgnoreCase(span.getSpanKind())) return LineageNodeType.API_REQUEST;
        if ("CLIENT".equalsIgnoreCase(span.getSpanKind())) return LineageNodeType.EXTERNAL_API_CALL;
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
            if (e.getEventType() == LifecycleEventType.OPERATION_CANCELLED && e.getCpuTimeMs() != null) cancelCpu = e.getCpuTimeMs();
            if (e.getEventType() == LifecycleEventType.OPERATION_COMPLETED && e.getCpuTimeMs() != null) completeCpu = e.getCpuTimeMs();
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

    private Set<String> parseConsumers(String json) {
        Set<String> set = new LinkedHashSet<>();
        if (json == null || json.isBlank()) return set;
        try {
            List<?> list = objectMapper.readValue(json, List.class);
            for (Object o : list) if (o != null) set.add(o.toString());
        } catch (Exception ignored) {}
        return set;
    }

    private String serializeConsumers(Set<String> consumers) {
        try {
            return objectMapper.writeValueAsString(consumers);
        } catch (Exception e) {
            return "[]";
        }
    }
}
