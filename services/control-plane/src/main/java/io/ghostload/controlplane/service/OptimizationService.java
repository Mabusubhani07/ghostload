package io.ghostload.controlplane.service;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.domain.ComputationEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.MembershipEntity;
import io.ghostload.controlplane.domain.OptimizationActionEntity;
import io.ghostload.controlplane.domain.OrganizationEntity;
import io.ghostload.controlplane.repository.ComputationRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.OptimizationActionRepository;
import io.ghostload.controlplane.repository.OrganizationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Controlled Optimization Controller (Phase 5).
 * Enforces OBSERVE default mode, dry runs, approval workflows, mandatory side-effect protection,
 * cancellation-contract opt-in, audit logging, and reversible rollback.
 */
@Service
public class OptimizationService {

    private final TenantAccessService tenantAccessService;
    private final OrganizationRepository organizationRepository;
    private final OptimizationActionRepository actionRepository;
    private final FindingRepository findingRepository;
    private final ComputationRepository computationRepository;
    private final AuditService auditService;

    public OptimizationService(TenantAccessService tenantAccessService,
                               OrganizationRepository organizationRepository,
                               OptimizationActionRepository actionRepository,
                               FindingRepository findingRepository,
                               ComputationRepository computationRepository,
                               AuditService auditService) {
        this.tenantAccessService = tenantAccessService;
        this.organizationRepository = organizationRepository;
        this.actionRepository = actionRepository;
        this.findingRepository = findingRepository;
        this.computationRepository = computationRepository;
        this.auditService = auditService;
    }

    public List<OptimizationActionEntity> listActions(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return actionRepository.findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(env.getOrganizationId(), env.getId());
    }

    @Transactional
    public OptimizationActionEntity createAction(AuthenticatedUser user, String environmentId,
                                                 String recommendationId, String findingId,
                                                 String actionType, String targetService, String targetOperation,
                                                 boolean dryRun, boolean cancellationContractVerified, String rollbackPlan) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        MembershipEntity membership = tenantAccessService.requireMembership(user, env.getOrganizationId());
        if (!membership.getRole().canTriageFindings()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot stage optimization actions.");
        }

        // Safety invariant: NEVER allow optimization actions against a computation with mandatorySideEffect=true
        Long baselineAvoidable = null;
        if (findingId != null && !findingId.isBlank()) {
            FindingEntity f = findingRepository.findByIdAndOrganizationId(findingId, env.getOrganizationId()).orElse(null);
            if (f != null) {
                baselineAvoidable = f.getAvoidableCpuMs();
                ComputationEntity c = computationRepository.findByIdAndOrganizationId(f.getComputationId(), env.getOrganizationId()).orElse(null);
                if (c != null && c.isMandatorySideEffect()) {
                    throw new ApiException(HttpStatus.CONFLICT, "MANDATORY_SIDE_EFFECT_PROTECTED",
                            "Automatic optimization is strictly blocked for operations with mandatory side effects.");
                }
            }
        }

        OptimizationActionEntity action = new OptimizationActionEntity();
        action.setId(UUID.randomUUID().toString());
        action.setOrganizationId(env.getOrganizationId());
        action.setEnvironmentId(env.getId());
        action.setRecommendationId(recommendationId);
        action.setFindingId(findingId);
        action.setActionType(actionType);
        action.setTargetService(targetService);
        action.setTargetOperation(targetOperation);
        action.setDryRun(dryRun);
        action.setCancellationContractVerified(cancellationContractVerified);
        action.setStatus("PENDING_APPROVAL");
        action.setRequestedByEmail(user.email());
        action.setRollbackPlan(rollbackPlan != null && !rollbackPlan.isBlank()
                ? rollbackPlan : "Revert configuration override and restore prior execution path.");
        action.setBaselineAvoidableCpuMs(baselineAvoidable);
        action.setCreatedAt(Instant.now());
        actionRepository.save(action);

        auditService.record(env.getOrganizationId(), user.userId(), user.email(), "OPTIMIZATION_STAGED",
                "OPTIMIZATION_ACTION", action.getId(), Map.of("dryRun", dryRun, "actionType", actionType));
        return action;
    }

    @Transactional
    public OptimizationActionEntity approve(AuthenticatedUser user, String actionId) {
        OptimizationActionEntity action = actionRepository.findById(actionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACTION_NOT_FOUND", "Optimization action not found."));
        MembershipEntity membership = tenantAccessService.requireMembership(user, action.getOrganizationId());
        if (!membership.getRole().canManageCredentials()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot approve optimization actions.");
        }
        action.setStatus("APPROVED");
        action.setApprovedByEmail(user.email());
        actionRepository.save(action);

        auditService.record(action.getOrganizationId(), user.userId(), user.email(), "OPTIMIZATION_APPROVED",
                "OPTIMIZATION_ACTION", action.getId(), Map.of("dryRun", action.isDryRun()));
        return action;
    }

    @Transactional
    public OptimizationActionEntity execute(AuthenticatedUser user, String actionId) {
        OptimizationActionEntity action = actionRepository.findById(actionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACTION_NOT_FOUND", "Optimization action not found."));
        MembershipEntity membership = tenantAccessService.requireMembership(user, action.getOrganizationId());
        if (!membership.getRole().canManageCredentials()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot execute optimization actions.");
        }
        if (!"APPROVED".equals(action.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "APPROVAL_REQUIRED", "Optimization action must be APPROVED before execution.");
        }

        OrganizationEntity org = organizationRepository.findById(action.getOrganizationId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORG_NOT_FOUND", "Organization not found."));

        if (!action.isDryRun()) {
            if (!"CONTROLLED_OPTIMIZATION".equals(org.getOperatingMode())) {
                throw new ApiException(HttpStatus.CONFLICT, "MODE_LOCKED",
                        "Organization operating mode is '" + org.getOperatingMode()
                                + "'. Switch explicitly to CONTROLLED_OPTIMIZATION to execute non-dry-run actions.");
            }
            if (!action.isCancellationContractVerified()) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTRACT_REQUIRED",
                        "Application-defined cancellation contract opt-in must be verified before live execution.");
            }
        }

        action.setStatus(action.isDryRun() ? "DRY_RUN_COMPLETED" : "EXECUTED");
        action.setExecutedAt(Instant.now());
        action.setExecutionResultJson("{\"mode\":\"" + (action.isDryRun() ? "DRY_RUN" : "CONTROLLED_OPTIMIZATION")
                + "\",\"reversible\":true,\"timestamp\":\"" + Instant.now() + "\"}");
        actionRepository.save(action);

        auditService.record(action.getOrganizationId(), user.userId(), user.email(), "OPTIMIZATION_EXECUTED",
                "OPTIMIZATION_ACTION", action.getId(), Map.of("status", action.getStatus(), "dryRun", action.isDryRun()));
        return action;
    }

    @Transactional
    public OptimizationActionEntity rollback(AuthenticatedUser user, String actionId) {
        OptimizationActionEntity action = actionRepository.findById(actionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACTION_NOT_FOUND", "Optimization action not found."));
        MembershipEntity membership = tenantAccessService.requireMembership(user, action.getOrganizationId());
        if (!membership.getRole().canManageCredentials()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot roll back optimization actions.");
        }

        action.setStatus("ROLLED_BACK");
        action.setRolledBackAt(Instant.now());
        actionRepository.save(action);

        auditService.record(action.getOrganizationId(), user.userId(), user.email(), "OPTIMIZATION_ROLLED_BACK",
                "OPTIMIZATION_ACTION", action.getId(), Map.of("targetService", action.getTargetService()));
        return action;
    }
}
