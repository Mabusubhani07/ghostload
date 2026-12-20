package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.MonitoredServiceEntity;
import io.ghostload.controlplane.repository.MonitoredServiceRepository;
import io.ghostload.controlplane.service.OverviewService;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class OverviewController {

    private final OverviewService overviewService;
    private final TenantAccessService tenantAccessService;
    private final MonitoredServiceRepository serviceRepository;

    public OverviewController(OverviewService overviewService, TenantAccessService tenantAccessService,
                              MonitoredServiceRepository serviceRepository) {
        this.overviewService = overviewService;
        this.tenantAccessService = tenantAccessService;
        this.serviceRepository = serviceRepository;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(@AuthenticationPrincipal AuthenticatedUser user,
                                        @RequestParam String environmentId) {
        return overviewService.getEnvironmentOverview(user, environmentId);
    }

    @GetMapping("/services")
    public List<MonitoredServiceEntity> services(@AuthenticationPrincipal AuthenticatedUser user,
                                                 @RequestParam String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return serviceRepository.findByOrganizationIdAndEnvironmentIdOrderByLastSeenAtDesc(env.getOrganizationId(), env.getId());
    }
}
