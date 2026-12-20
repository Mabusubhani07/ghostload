package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.OrganizationEntity;
import io.ghostload.controlplane.domain.ProjectEntity;
import io.ghostload.controlplane.service.OrganizationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    public record CreateOrgRequest(@NotBlank @Size(min = 2, max = 120) String name) {}
    public record CreateProjectRequest(@NotBlank @Size(min = 2, max = 120) String name, @Size(max = 500) String description) {}
    public record CreateEnvironmentRequest(@NotBlank @Size(min = 2, max = 80) String name, String envType, boolean workloadLab) {}

    @GetMapping("/organizations")
    public List<OrganizationService.OrganizationWithRole> listOrganizations(@AuthenticationPrincipal AuthenticatedUser user) {
        return organizationService.listUserOrganizations(user);
    }

    @PostMapping("/organizations")
    @ResponseStatus(HttpStatus.CREATED)
    public OrganizationEntity createOrganization(@AuthenticationPrincipal AuthenticatedUser user,
                                                 @Valid @RequestBody CreateOrgRequest req) {
        return organizationService.createOrganization(user, req.name());
    }

    @GetMapping("/organizations/{orgId}/projects")
    public List<ProjectEntity> listProjects(@AuthenticationPrincipal AuthenticatedUser user,
                                            @PathVariable String orgId) {
        return organizationService.listProjects(user, orgId);
    }

    @PostMapping("/organizations/{orgId}/projects")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectEntity createProject(@AuthenticationPrincipal AuthenticatedUser user,
                                       @PathVariable String orgId,
                                       @Valid @RequestBody CreateProjectRequest req) {
        return organizationService.createProject(user, orgId, req.name(), req.description());
    }

    @GetMapping("/organizations/{orgId}/environments")
    public List<EnvironmentEntity> listOrgEnvironments(@AuthenticationPrincipal AuthenticatedUser user,
                                                       @PathVariable String orgId) {
        return organizationService.listOrganizationEnvironments(user, orgId);
    }

    @GetMapping("/projects/{projectId}/environments")
    public List<EnvironmentEntity> listProjectEnvironments(@AuthenticationPrincipal AuthenticatedUser user,
                                                           @PathVariable String projectId) {
        return organizationService.listEnvironments(user, projectId);
    }

    @PostMapping("/projects/{projectId}/environments")
    @ResponseStatus(HttpStatus.CREATED)
    public EnvironmentEntity createEnvironment(@AuthenticationPrincipal AuthenticatedUser user,
                                               @PathVariable String projectId,
                                               @Valid @RequestBody CreateEnvironmentRequest req) {
        return organizationService.createEnvironment(user, projectId, req.name(), req.envType(), req.workloadLab());
    }
}
