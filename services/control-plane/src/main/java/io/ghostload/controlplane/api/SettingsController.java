package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.domain.MembershipEntity;
import io.ghostload.controlplane.domain.OrganizationEntity;
import io.ghostload.controlplane.domain.PlatformSettingsEntity;
import io.ghostload.controlplane.domain.UserEntity;
import io.ghostload.controlplane.repository.MembershipRepository;
import io.ghostload.controlplane.repository.OrganizationRepository;
import io.ghostload.controlplane.repository.PlatformSettingsRepository;
import io.ghostload.controlplane.repository.UserRepository;
import io.ghostload.controlplane.service.AuditService;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SettingsController {

    private static final Set<String> VALID_MODES = Set.of("OBSERVE", "RECOMMEND", "CONTROLLED_OPTIMIZATION");

    private final TenantAccessService tenantAccessService;
    private final PlatformSettingsRepository settingsRepository;
    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public SettingsController(TenantAccessService tenantAccessService,
                              PlatformSettingsRepository settingsRepository,
                              OrganizationRepository organizationRepository,
                              MembershipRepository membershipRepository,
                              UserRepository userRepository,
                              AuditService auditService) {
        this.tenantAccessService = tenantAccessService;
        this.settingsRepository = settingsRepository;
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public record UpdateSettingsRequest(int retentionDays, long observationWindowMs, long abandonedMinPostCancelMs) {}
    public record UpdateModeRequest(String operatingMode) {}

    @GetMapping("/settings")
    public PlatformSettingsEntity getSettings(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam String organizationId) {
        tenantAccessService.requireMembership(user, organizationId);
        return settingsRepository.findByOrganizationId(organizationId).orElseGet(() -> {
            PlatformSettingsEntity s = new PlatformSettingsEntity();
            s.setId("default-" + organizationId);
            s.setOrganizationId(organizationId);
            s.setRetentionDays(30);
            s.setObservationWindowMs(30000L);
            s.setAbandonedMinPostCancelMs(150L);
            s.setUpdatedAt(Instant.now());
            return s;
        });
    }

    @PutMapping("/settings")
    public PlatformSettingsEntity updateSettings(@AuthenticationPrincipal AuthenticatedUser user,
                                                 @RequestParam String organizationId,
                                                 @RequestBody UpdateSettingsRequest req) {
        MembershipEntity m = tenantAccessService.requireMembership(user, organizationId);
        if (!m.getRole().canManageOrg()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Only Owners/Administrators can update platform settings.");
        }
        PlatformSettingsEntity s = settingsRepository.findByOrganizationId(organizationId).orElseGet(() -> {
            PlatformSettingsEntity p = new PlatformSettingsEntity();
            p.setId(UUID.randomUUID().toString());
            p.setOrganizationId(organizationId);
            return p;
        });
        s.setRetentionDays(Math.max(1, Math.min(3650, req.retentionDays())));
        s.setObservationWindowMs(Math.max(1000L, Math.min(600_000L, req.observationWindowMs())));
        s.setAbandonedMinPostCancelMs(Math.max(10L, Math.min(60_000L, req.abandonedMinPostCancelMs())));
        s.setUpdatedAt(Instant.now());
        settingsRepository.save(s);
        auditService.record(organizationId, user.userId(), user.email(), "SETTINGS_UPDATED", "PLATFORM_SETTINGS", s.getId(),
                Map.of("retentionDays", s.getRetentionDays()));
        return s;
    }

    @PutMapping("/organizations/{orgId}/operating-mode")
    public OrganizationEntity updateOperatingMode(@AuthenticationPrincipal AuthenticatedUser user,
                                                  @PathVariable String orgId,
                                                  @RequestBody UpdateModeRequest req) {
        MembershipEntity m = tenantAccessService.requireMembership(user, orgId);
        if (!m.getRole().canManageOrg()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Only Owners/Administrators can change operating mode.");
        }
        String mode = req.operatingMode() != null ? req.operatingMode().trim().toUpperCase() : "";
        if (!VALID_MODES.contains(mode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MODE", "Operating mode must be OBSERVE, RECOMMEND, or CONTROLLED_OPTIMIZATION.");
        }
        OrganizationEntity org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORG_NOT_FOUND", "Organization not found."));
        String previous = org.getOperatingMode();
        org.setOperatingMode(mode);
        organizationRepository.save(org);
        auditService.record(orgId, user.userId(), user.email(), "OPERATING_MODE_CHANGED", "ORGANIZATION", orgId,
                Map.of("from", previous, "to", mode));
        return org;
    }

    @GetMapping("/organizations/{orgId}/members")
    public List<Map<String, Object>> listMembers(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String orgId) {
        tenantAccessService.requireMembership(user, orgId);
        return membershipRepository.findByOrganizationId(orgId).stream().map(m -> {
            UserEntity u = userRepository.findById(m.getUserId()).orElse(null);
            return Map.<String, Object>of(
                    "membershipId", m.getId(),
                    "userId", m.getUserId(),
                    "email", u != null ? u.getEmail() : "unknown",
                    "fullName", u != null ? u.getFullName() : "unknown",
                    "role", m.getRole().name(),
                    "joinedAt", m.getCreatedAt().toString()
            );
        }).toList();
    }
}
