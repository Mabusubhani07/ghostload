package io.ghostload.controlplane.api;

import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.domain.AlertEventEntity;
import io.ghostload.controlplane.domain.AlertRuleEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.repository.AlertEventRepository;
import io.ghostload.controlplane.repository.AlertRuleRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.service.AuditService;
import io.ghostload.controlplane.service.TenantAccessService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {

    private final TenantAccessService tenantAccessService;
    private final AlertRuleRepository ruleRepository;
    private final AlertEventRepository eventRepository;
    private final FindingRepository findingRepository;
    private final AuditService auditService;

    public AlertController(TenantAccessService tenantAccessService,
                           AlertRuleRepository ruleRepository,
                           AlertEventRepository eventRepository,
                           FindingRepository findingRepository,
                           AuditService auditService) {
        this.tenantAccessService = tenantAccessService;
        this.ruleRepository = ruleRepository;
        this.eventRepository = eventRepository;
        this.findingRepository = findingRepository;
        this.auditService = auditService;
    }

    public record CreateAlertRuleRequest(@NotBlank String name, @NotBlank String metricType, double thresholdValue, String severity) {}

    @GetMapping("/rules")
    public List<AlertRuleEntity> listRules(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return ruleRepository.findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(env.getOrganizationId(), env.getId());
    }

    @PostMapping("/rules")
    @ResponseStatus(HttpStatus.CREATED)
    public AlertRuleEntity createRule(@AuthenticationPrincipal AuthenticatedUser user,
                                      @RequestParam String environmentId,
                                      @Valid @RequestBody CreateAlertRuleRequest req) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        AlertRuleEntity rule = new AlertRuleEntity();
        rule.setId(UUID.randomUUID().toString());
        rule.setOrganizationId(env.getOrganizationId());
        rule.setEnvironmentId(env.getId());
        rule.setName(req.name().trim());
        rule.setMetricType(req.metricType().trim().toUpperCase());
        rule.setThresholdValue(req.thresholdValue());
        rule.setSeverity(req.severity() != null && !req.severity().isBlank() ? req.severity().toUpperCase() : "HIGH");
        rule.setEnabled(true);
        rule.setCreatedAt(Instant.now());
        ruleRepository.save(rule);
        auditService.record(env.getOrganizationId(), user.userId(), user.email(), "ALERT_RULE_CREATED", "ALERT_RULE", rule.getId(), Map.of("name", rule.getName()));
        return rule;
    }

    @PostMapping("/evaluate")
    public List<AlertEventEntity> evaluate(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        List<AlertRuleEntity> rules = ruleRepository.findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(env.getOrganizationId(), env.getId());
        List<FindingEntity> openFindings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(env.getOrganizationId(), env.getId(), PageRequest.of(0, 200))
                .stream().filter(f -> f.getStatus() == FindingStatus.OPEN || f.getStatus() == FindingStatus.ACKNOWLEDGED).toList();

        long openCount = openFindings.size();
        long avoidableCpuMs = openFindings.stream().mapToLong(f -> f.getAvoidableCpuMs() != null ? f.getAvoidableCpuMs() : 0L).sum();

        List<AlertEventEntity> triggered = new ArrayList<>();
        for (AlertRuleEntity r : rules) {
            if (!r.isEnabled()) continue;
            double observed = "AVOIDABLE_CPU_MS".equals(r.getMetricType()) ? (double) avoidableCpuMs : (double) openCount;
            if (observed >= r.getThresholdValue()) {
                AlertEventEntity ev = new AlertEventEntity();
                ev.setId(UUID.randomUUID().toString());
                ev.setOrganizationId(env.getOrganizationId());
                ev.setEnvironmentId(env.getId());
                ev.setAlertRuleId(r.getId());
                ev.setSeverity(r.getSeverity());
                ev.setTitle("Alert triggered: " + r.getName());
                ev.setMessage("Observed " + r.getMetricType() + " = " + observed + " exceeded threshold " + r.getThresholdValue());
                ev.setStatus("OPEN");
                ev.setTriggeredAt(Instant.now());
                eventRepository.save(ev);
                triggered.add(ev);
            }
        }
        return triggered;
    }

    @GetMapping
    public List<AlertEventEntity> listEvents(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return eventRepository.findByOrganizationIdAndEnvironmentIdOrderByTriggeredAtDesc(env.getOrganizationId(), env.getId());
    }

    @PostMapping("/{alertId}/acknowledge")
    public AlertEventEntity acknowledge(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String alertId) {
        AlertEventEntity ev = eventRepository.findById(alertId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Alert event not found."));
        tenantAccessService.requireMembership(user, ev.getOrganizationId());
        ev.setStatus("ACKNOWLEDGED");
        ev.setAcknowledgedByEmail(user.email());
        ev.setAcknowledgedAt(Instant.now());
        eventRepository.save(ev);
        auditService.record(ev.getOrganizationId(), user.userId(), user.email(), "ALERT_ACKNOWLEDGED", "ALERT_EVENT", ev.getId(), Map.of());
        return ev;
    }
}
