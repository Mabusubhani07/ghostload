package io.ghostload.controlplane.service;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.config.JwtTokenService;
import io.ghostload.controlplane.domain.MembershipEntity;
import io.ghostload.controlplane.domain.OrganizationEntity;
import io.ghostload.controlplane.domain.Role;
import io.ghostload.controlplane.domain.UserEntity;
import io.ghostload.controlplane.repository.MembershipRepository;
import io.ghostload.controlplane.repository.OrganizationRepository;
import io.ghostload.controlplane.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AuditService auditService;

    public AuthService(UserRepository userRepository, OrganizationRepository organizationRepository,
                       MembershipRepository membershipRepository, PasswordEncoder passwordEncoder,
                       JwtTokenService jwtTokenService, AuditService auditService) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.auditService = auditService;
    }

    public record AuthResult(String accessToken, long expiresInSeconds, AuthenticatedUser user, String defaultOrganizationId) {}

    @Transactional
    public AuthResult register(String email, String fullName, String password, String organizationName) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "An account with this email already exists.");
        }

        Instant now = Instant.now();
        UserEntity user = new UserEntity(
                UUID.randomUUID().toString(),
                normalizedEmail,
                fullName.trim(),
                passwordEncoder.encode(password),
                now
        );
        userRepository.save(user);

        String orgName = (organizationName == null || organizationName.isBlank())
                ? fullName.trim() + " Workspace"
                : organizationName.trim();
        String baseSlug = orgName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (baseSlug.isBlank()) baseSlug = "org";
        String slug = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6);

        OrganizationEntity org = new OrganizationEntity(UUID.randomUUID().toString(), orgName, slug, "OBSERVE", now);
        organizationRepository.save(org);

        MembershipEntity membership = new MembershipEntity(
                UUID.randomUUID().toString(), org.getId(), user.getId(), Role.ORGANIZATION_OWNER, now);
        membershipRepository.save(membership);

        auditService.record(org.getId(), user.getId(), user.getEmail(), "AUTH_REGISTER", "ORGANIZATION", org.getId(),
                Map.of("role", Role.ORGANIZATION_OWNER.name()));

        AuthenticatedUser principal = new AuthenticatedUser(user.getId(), user.getEmail(), user.getFullName());
        String token = jwtTokenService.issueToken(principal);
        return new AuthResult(token, jwtTokenService.getTtlSeconds(), principal, org.getId());
    }

    public AuthResult login(String email, String password) {
        UserEntity user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password."));

        if (!user.isActive() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        String defaultOrgId = membershipRepository.findByUserId(user.getId()).stream()
                .findFirst()
                .map(MembershipEntity::getOrganizationId)
                .orElse(null);

        if (defaultOrgId != null) {
            auditService.record(defaultOrgId, user.getId(), user.getEmail(), "AUTH_LOGIN", "USER", user.getId(), Map.of());
        }

        AuthenticatedUser principal = new AuthenticatedUser(user.getId(), user.getEmail(), user.getFullName());
        String token = jwtTokenService.issueToken(principal);
        return new AuthResult(token, jwtTokenService.getTtlSeconds(), principal, defaultOrgId);
    }
}
