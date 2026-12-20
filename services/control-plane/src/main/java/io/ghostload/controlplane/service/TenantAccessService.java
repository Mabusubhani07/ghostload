package io.ghostload.controlplane.service;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.MembershipEntity;
import io.ghostload.controlplane.repository.EnvironmentRepository;
import io.ghostload.controlplane.repository.MembershipRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TenantAccessService {

    private final MembershipRepository membershipRepository;
    private final EnvironmentRepository environmentRepository;

    public TenantAccessService(MembershipRepository membershipRepository, EnvironmentRepository environmentRepository) {
        this.membershipRepository = membershipRepository;
        this.environmentRepository = environmentRepository;
    }

    public MembershipEntity requireMembership(AuthenticatedUser user, String organizationId) {
        return membershipRepository.findByOrganizationIdAndUserId(organizationId, user.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "TENANT_ACCESS_DENIED",
                        "You do not have access to this organization."));
    }

    public EnvironmentEntity requireEnvironmentAccess(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ENVIRONMENT_NOT_FOUND",
                        "Environment not found."));
        requireMembership(user, env.getOrganizationId());
        return env;
    }
}
