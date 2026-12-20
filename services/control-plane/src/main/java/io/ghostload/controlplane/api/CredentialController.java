package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.ApiCredentialEntity;
import io.ghostload.controlplane.service.ApiCredentialService;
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

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class CredentialController {

    private final ApiCredentialService credentialService;

    public CredentialController(ApiCredentialService credentialService) {
        this.credentialService = credentialService;
    }

    public record CreateCredentialRequest(@NotBlank @Size(min = 2, max = 120) String name) {}

    public record CredentialDto(
            String id, String organizationId, String projectId, String environmentId,
            String name, String keyPrefix, String scopes, boolean revoked,
            Instant revokedAt, Instant lastUsedAt, Instant createdAt
    ) {
        static CredentialDto from(ApiCredentialEntity e) {
            return new CredentialDto(e.getId(), e.getOrganizationId(), e.getProjectId(), e.getEnvironmentId(),
                    e.getName(), e.getKeyPrefix(), e.getScopes(), e.isRevoked(),
                    e.getRevokedAt(), e.getLastUsedAt(), e.getCreatedAt());
        }
    }

    @GetMapping("/environments/{envId}/credentials")
    public List<CredentialDto> list(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String envId) {
        return credentialService.listCredentials(user, envId).stream().map(CredentialDto::from).toList();
    }

    @PostMapping("/environments/{envId}/credentials")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedUser user,
                                      @PathVariable String envId,
                                      @Valid @RequestBody CreateCredentialRequest req) {
        ApiCredentialService.CreatedCredential created = credentialService.createCredential(user, envId, req.name());
        return Map.of(
                "credential", CredentialDto.from(created.metadata()),
                "apiKey", created.plaintextKey(),
                "warning", "Store this key securely now. Plaintext ingestion keys cannot be retrieved again."
        );
    }

    @PostMapping("/credentials/{credId}/revoke")
    public CredentialDto revoke(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable String credId) {
        return CredentialDto.from(credentialService.revokeCredential(user, credId));
    }
}
