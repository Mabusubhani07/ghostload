package io.ghostload.controlplane.service;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.MembershipEntity;
import io.ghostload.controlplane.domain.OrganizationEntity;
import io.ghostload.controlplane.domain.ProjectEntity;
import io.ghostload.controlplane.domain.Role;
import io.ghostload.controlplane.repository.EnvironmentRepository;
import io.ghostload.controlplane.repository.MembershipRepository;
import io.ghostload.controlplane.repository.OrganizationRepository;
import io.ghostload.controlplane.repository.ProjectRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final ProjectRepository projectRepository;
    private final EnvironmentRepository environmentRepository;
    private final TenantAccessService tenantAccessService;
    private final AuditService auditService;

    public OrganizationService(OrganizationRepository organizationRepository, MembershipRepository membershipRepository,
                               ProjectRepository projectRepository, EnvironmentRepository environmentRepository,
                               TenantAccessService tenantAccessService, AuditService auditService) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.projectRepository = projectRepository;
        this.environmentRepository = environmentRepository;
        this.tenantAccessService = tenantAccessService;
        this.auditService = auditService;
    }

    public record OrganizationWithRole(OrganizationEntity organization, Role role) {}

    public List<OrganizationWithRole> listUserOrganizations(AuthenticatedUser user) {
        return membershipRepository.findByUserId(user.userId()).stream()
                .map(m -> organizationRepository.findById(m.getOrganizationId())
                        .map(org -> new OrganizationWithRole(org, m.getRole()))
                        .orElse(null))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Transactional
    public OrganizationEntity createOrganization(AuthenticatedUser user, String name) {
        Instant now = Instant.now();
        String slug = toSlug(name) + "-" + UUID.randomUUID().toString().substring(0, 6);
        OrganizationEntity org = new OrganizationEntity(UUID.randomUUID().toString(), name.trim(), slug, "OBSERVE", now);
        organizationRepository.save(org);
        membershipRepository.save(new MembershipEntity(UUID.randomUUID().toString(), org.getId(), user.userId(), Role.ORGANIZATION_OWNER, now));
        auditService.record(org.getId(), user.userId(), user.email(), "ORGANIZATION_CREATED", "ORGANIZATION", org.getId(), Map.of("name", org.getName()));
        return org;
    }

    public List<ProjectEntity> listProjects(AuthenticatedUser user, String orgId) {
        tenantAccessService.requireMembership(user, orgId);
        return projectRepository.findByOrganizationIdOrderByCreatedAtAsc(orgId);
    }

    @Transactional
    public ProjectEntity createProject(AuthenticatedUser user, String orgId, String name, String description) {
        MembershipEntity membership = tenantAccessService.requireMembership(user, orgId);
        if (!membership.getRole().canManageCredentials()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot create projects.");
        }
        String slug = toSlug(name);
        if (projectRepository.existsByOrganizationIdAndSlug(orgId, slug)) {
            slug = slug + "-" + UUID.randomUUID().toString().substring(0, 4);
        }
        ProjectEntity project = new ProjectEntity(UUID.randomUUID().toString(), orgId, name.trim(), slug, description, Instant.now());
        projectRepository.save(project);
        auditService.record(orgId, user.userId(), user.email(), "PROJECT_CREATED", "PROJECT", project.getId(), Map.of("name", project.getName()));
        return project;
    }

    public List<EnvironmentEntity> listEnvironments(AuthenticatedUser user, String projectId) {
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PROJECT_NOT_FOUND", "Project not found."));
        tenantAccessService.requireMembership(user, project.getOrganizationId());
        return environmentRepository.findByProjectIdOrderByCreatedAtAsc(projectId);
    }

    public List<EnvironmentEntity> listOrganizationEnvironments(AuthenticatedUser user, String orgId) {
        tenantAccessService.requireMembership(user, orgId);
        return environmentRepository.findByOrganizationIdOrderByCreatedAtAsc(orgId);
    }

    @Transactional
    public EnvironmentEntity createEnvironment(AuthenticatedUser user, String projectId, String name, String envType, boolean workloadLab) {
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PROJECT_NOT_FOUND", "Project not found."));
        MembershipEntity membership = tenantAccessService.requireMembership(user, project.getOrganizationId());
        if (!membership.getRole().canManageCredentials()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot create environments.");
        }
        String slug = toSlug(name);
        if (environmentRepository.existsByProjectIdAndSlug(projectId, slug)) {
            slug = slug + "-" + UUID.randomUUID().toString().substring(0, 4);
        }
        String normalizedType = (envType == null || envType.isBlank()) ? "DEVELOPMENT" : envType.trim().toUpperCase(Locale.ROOT);
        EnvironmentEntity env = new EnvironmentEntity(
                UUID.randomUUID().toString(), project.getOrganizationId(), projectId, name.trim(), slug, normalizedType, workloadLab, Instant.now());
        environmentRepository.save(env);
        auditService.record(project.getOrganizationId(), user.userId(), user.email(), "ENVIRONMENT_CREATED", "ENVIRONMENT", env.getId(),
                Map.of("name", env.getName(), "workloadLab", workloadLab));
        return env;
    }

    private String toSlug(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return s.isBlank() ? "item" : s;
    }
}
