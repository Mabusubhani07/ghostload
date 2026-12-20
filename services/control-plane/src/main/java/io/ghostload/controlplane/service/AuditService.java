package io.ghostload.controlplane.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.ghostload.controlplane.config.CorrelationIdFilter;
import io.ghostload.controlplane.domain.AuditEventEntity;
import io.ghostload.controlplane.repository.AuditEventRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void record(String organizationId, String actorUserId, String actorEmail,
                       String action, String resourceType, String resourceId, Map<String, Object> details) {
        String detailsJson = null;
        if (details != null && !details.isEmpty()) {
            try {
                detailsJson = objectMapper.writeValueAsString(details);
            } catch (Exception ignored) {
                detailsJson = "{}";
            }
        }
        AuditEventEntity event = new AuditEventEntity(
                UUID.randomUUID().toString(),
                organizationId,
                actorUserId,
                actorEmail,
                action,
                resourceType,
                resourceId,
                detailsJson,
                MDC.get(CorrelationIdFilter.MDC_KEY),
                Instant.now()
        );
        repository.save(event);
    }
}
