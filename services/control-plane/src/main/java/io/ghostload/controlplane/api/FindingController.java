package io.ghostload.controlplane.api;

import io.ghostload.contracts.v1.FindingStatus;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.config.GlobalExceptionHandler.ApiException;
import io.ghostload.controlplane.domain.DetectionRuleEntity;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingCommentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.MembershipEntity;
import io.ghostload.controlplane.repository.DetectionRuleRepository;
import io.ghostload.controlplane.repository.FindingCommentRepository;
import io.ghostload.controlplane.repository.FindingEvidenceRepository;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.service.AuditService;
import io.ghostload.controlplane.service.TenantAccessService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class FindingController {

    private final TenantAccessService tenantAccessService;
    private final FindingRepository findingRepository;
    private final FindingEvidenceRepository evidenceRepository;
    private final FindingCommentRepository commentRepository;
    private final DetectionRuleRepository ruleRepository;
    private final AuditService auditService;

    public FindingController(TenantAccessService tenantAccessService,
                             FindingRepository findingRepository,
                             FindingEvidenceRepository evidenceRepository,
                             FindingCommentRepository commentRepository,
                             DetectionRuleRepository ruleRepository,
                             AuditService auditService) {
        this.tenantAccessService = tenantAccessService;
        this.findingRepository = findingRepository;
        this.evidenceRepository = evidenceRepository;
        this.commentRepository = commentRepository;
        this.ruleRepository = ruleRepository;
        this.auditService = auditService;
    }

    public record UpdateStatusRequest(@NotNull FindingStatus status, String note) {}
    public record CreateCommentRequest(@NotBlank @Size(max = 2000) String body) {}

    @GetMapping("/rules")
    public List<DetectionRuleEntity> listRules() {
        return ruleRepository.findAll();
    }

    @GetMapping("/findings")
    public List<FindingEntity> listFindings(@AuthenticationPrincipal AuthenticatedUser user,
                                            @RequestParam String environmentId,
                                            @RequestParam(defaultValue = "100") int limit) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        int bounded = Math.max(1, Math.min(200, limit));
        return findingRepository.findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(
                env.getOrganizationId(), env.getId(), PageRequest.of(0, bounded));
    }

    @GetMapping("/findings/{findingId}")
    public Map<String, Object> getFinding(@AuthenticationPrincipal AuthenticatedUser user,
                                          @PathVariable String findingId) {
        FindingEntity finding = findingRepository.findById(findingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FINDING_NOT_FOUND", "Finding not found."));
        tenantAccessService.requireMembership(user, finding.getOrganizationId());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("finding", finding);
        out.put("evidence", evidenceRepository.findByFindingIdAndOrganizationIdOrderByObservedAtAsc(finding.getId(), finding.getOrganizationId()));
        out.put("comments", commentRepository.findByFindingIdAndOrganizationIdOrderByCreatedAtAsc(finding.getId(), finding.getOrganizationId()));
        return out;
    }

    @PatchMapping("/findings/{findingId}/status")
    public FindingEntity updateStatus(@AuthenticationPrincipal AuthenticatedUser user,
                                      @PathVariable String findingId,
                                      @Valid @RequestBody UpdateStatusRequest req) {
        FindingEntity finding = findingRepository.findById(findingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FINDING_NOT_FOUND", "Finding not found."));
        MembershipEntity membership = tenantAccessService.requireMembership(user, finding.getOrganizationId());
        if (!membership.getRole().canTriageFindings()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INSUFFICIENT_ROLE", "Role cannot update finding status.");
        }

        FindingStatus previous = finding.getStatus();
        finding.setStatus(req.status());
        if (req.status() == FindingStatus.RESOLVED || req.status() == FindingStatus.DISMISSED || req.status() == FindingStatus.FALSE_POSITIVE) {
            finding.setResolvedAt(Instant.now());
        } else {
            finding.setResolvedAt(null);
        }
        findingRepository.save(finding);

        if (req.note() != null && !req.note().isBlank()) {
            commentRepository.save(new FindingCommentEntity(
                    UUID.randomUUID().toString(), finding.getOrganizationId(), finding.getId(),
                    user.userId(), user.email(), "[Status: " + previous + " -> " + req.status() + "] " + req.note().trim(), Instant.now()
            ));
        }

        auditService.record(finding.getOrganizationId(), user.userId(), user.email(), "FINDING_STATUS_UPDATED",
                "FINDING", finding.getId(), Map.of("from", previous.name(), "to", req.status().name()));
        return finding;
    }

    @PostMapping("/findings/{findingId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public FindingCommentEntity addComment(@AuthenticationPrincipal AuthenticatedUser user,
                                           @PathVariable String findingId,
                                           @Valid @RequestBody CreateCommentRequest req) {
        FindingEntity finding = findingRepository.findById(findingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FINDING_NOT_FOUND", "Finding not found."));
        tenantAccessService.requireMembership(user, finding.getOrganizationId());

        FindingCommentEntity comment = commentRepository.save(new FindingCommentEntity(
                UUID.randomUUID().toString(), finding.getOrganizationId(), finding.getId(),
                user.userId(), user.email(), req.body().trim(), Instant.now()
        ));
        auditService.record(finding.getOrganizationId(), user.userId(), user.email(), "FINDING_COMMENT_ADDED",
                "FINDING", finding.getId(), Map.of("commentId", comment.getId()));
        return comment;
    }
}
