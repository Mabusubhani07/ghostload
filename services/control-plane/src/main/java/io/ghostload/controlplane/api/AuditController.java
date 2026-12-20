package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.AuditEventEntity;
import io.ghostload.controlplane.repository.AuditEventRepository;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditEventRepository auditRepository;
    private final TenantAccessService tenantAccessService;

    public AuditController(AuditEventRepository auditRepository, TenantAccessService tenantAccessService) {
        this.auditRepository = auditRepository;
        this.tenantAccessService = tenantAccessService;
    }

    @GetMapping
    public List<AuditEventEntity> list(@AuthenticationPrincipal AuthenticatedUser user,
                                       @RequestParam String organizationId,
                                       @RequestParam(defaultValue = "100") int limit) {
        tenantAccessService.requireMembership(user, organizationId);
        int bounded = Math.max(1, Math.min(250, limit));
        return auditRepository.findByOrganizationIdOrderByCreatedAtDesc(organizationId, PageRequest.of(0, bounded));
    }
}
