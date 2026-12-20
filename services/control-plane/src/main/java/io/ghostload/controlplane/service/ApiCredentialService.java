package io.ghostload.controlplane.service;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GhostloadProperties;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.config.IngestionPrincipal;
import io.ghostload.controlplane.domain.ApiCredentialEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.MembershipEntity;
import io.ghostload.controlplane.repository.ApiCredentialRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class ApiCredentialService {

    private final ApiCredentialRepository repository;
    private final TenantAccessService tenantAccessService;
    private final AuditService auditService;
    private final String pepper;
    private final SecureRandom secureRandom = new SecureRandom();

    public ApiCredentialService(ApiCredentialRepository repository, TenantAccessService tenantAccessService,
                                AuditService auditService, GhostloadProperties properties) {
        this.repository = repository;
        this.tenantAccessService = tenantAccessService;
        this.auditService = auditService;
        this.pepper = properties.credentials().pepper();
    }

    public record CreatedCredential(ApiCredentialEntity metadata, String plaintextKey) {}

    @Transactional
    public CreatedCredential createCredential(AuthenticatedUser user, String environmentId, String name) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        MembershipEntity membership = tenantAccessService.requireMembership(user, env.getOrganizationId());
        if (!membership.getRole().canManageCredentials()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot issue ingestion credentials.");
        }

        byte[] prefixBytes = new byte[6];
        byte[] secretBytes = new byte[24];
        secureRandom.nextBytes(prefixBytes);
        secureRandom.nextBytes(secretBytes);

        String prefix = "gl_live_" + HexFormat.of().formatHex(prefixBytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);
        String plaintext = prefix + "_" + secret;
        String hash = hashKey(plaintext);

        ApiCredentialEntity entity = new ApiCredentialEntity(
                UUID.randomUUID().toString(),
                env.getOrganizationId(),
                env.getProjectId(),
                env.getId(),
                name.trim(),
                prefix,
                hash,
                "telemetry:write",
                user.userId(),
                Instant.now()
        );
        repository.save(entity);
        auditService.record(env.getOrganizationId(), user.userId(), user.email(), "CREDENTIAL_CREATED", "API_CREDENTIAL",
                entity.getId(), Map.of("name", entity.getName(), "prefix", prefix, "environmentId", env.getId()));
        return new CreatedCredential(entity, plaintext);
    }

    public List<ApiCredentialEntity> listCredentials(AuthenticatedUser user, String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return repository.findByEnvironmentIdAndOrganizationIdOrderByCreatedAtDesc(env.getId(), env.getOrganizationId());
    }

    @Transactional
    public ApiCredentialEntity revokeCredential(AuthenticatedUser user, String credentialId) {
        ApiCredentialEntity cred = repository.findById(credentialId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CREDENTIAL_NOT_FOUND", "Credential not found."));
        MembershipEntity membership = tenantAccessService.requireMembership(user, cred.getOrganizationId());
        if (!membership.getRole().canManageCredentials()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot revoke credentials.");
        }
        cred.setRevoked(true);
        cred.setRevokedAt(Instant.now());
        repository.save(cred);
        auditService.record(cred.getOrganizationId(), user.userId(), user.email(), "CREDENTIAL_REVOKED", "API_CREDENTIAL",
                cred.getId(), Map.of("prefix", cred.getKeyPrefix()));
        return cred;
    }

    @Transactional
    public Optional<IngestionPrincipal> authenticateIngestionKey(String rawKey) {
        String hash = hashKey(rawKey);
        return repository.findByKeyHashAndRevokedFalse(hash).map(cred -> {
            cred.setLastUsedAt(Instant.now());
            repository.save(cred);
            return new IngestionPrincipal(
                    cred.getId(),
                    cred.getOrganizationId(),
                    cred.getProjectId(),
                    cred.getEnvironmentId(),
                    cred.getKeyPrefix()
            );
        });
    }

    private String hashKey(String rawKey) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((pepper + ":" + rawKey).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
