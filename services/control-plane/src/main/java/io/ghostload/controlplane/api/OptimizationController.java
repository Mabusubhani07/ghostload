package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.OptimizationActionEntity;
import io.ghostload.controlplane.domain.RecommendationEntity;
import io.ghostload.controlplane.service.OptimizationService;
import io.ghostload.controlplane.service.RecommendationEngine;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class OptimizationController {

    private final RecommendationEngine recommendationEngine;
    private final OptimizationService optimizationService;

    public OptimizationController(RecommendationEngine recommendationEngine, OptimizationService optimizationService) {
        this.recommendationEngine = recommendationEngine;
        this.optimizationService = optimizationService;
    }

    public record StageOptimizationRequest(
            String recommendationId,
            String findingId,
            @NotBlank String actionType,
            @NotBlank String targetService,
            @NotBlank String targetOperation,
            boolean dryRun,
            boolean cancellationContractVerified,
            String rollbackPlan
    ) {}

    @GetMapping("/recommendations")
    public List<RecommendationEntity> recommendations(@AuthenticationPrincipal AuthenticatedUser user,
                                                      @RequestParam String environmentId) {
        return recommendationEngine.listAndGenerate(user, environmentId);
    }

    @GetMapping("/optimizations")
    public List<OptimizationActionEntity> listOptimizations(@AuthenticationPrincipal AuthenticatedUser user,
                                                            @RequestParam String environmentId) {
        return optimizationService.listActions(user, environmentId);
    }

    @PostMapping("/optimizations")
    @ResponseStatus(HttpStatus.CREATED)
    public OptimizationActionEntity stage(@AuthenticationPrincipal AuthenticatedUser user,
                                          @RequestParam String environmentId,
                                          @Valid @RequestBody StageOptimizationRequest req) {
        return optimizationService.createAction(user, environmentId, req.recommendationId(), req.findingId(),
                req.actionType(), req.targetService(), req.targetOperation(),
                req.dryRun(), req.cancellationContractVerified(), req.rollbackPlan());
    }

    @PostMapping("/optimizations/{actionId}/approve")
    public OptimizationActionEntity approve(@AuthenticationPrincipal AuthenticatedUser user,
                                            @PathVariable String actionId) {
        return optimizationService.approve(user, actionId);
    }

    @PostMapping("/optimizations/{actionId}/execute")
    public OptimizationActionEntity execute(@AuthenticationPrincipal AuthenticatedUser user,
                                            @PathVariable String actionId) {
        return optimizationService.execute(user, actionId);
    }

    @PostMapping("/optimizations/{actionId}/rollback")
    public OptimizationActionEntity rollback(@AuthenticationPrincipal AuthenticatedUser user,
                                             @PathVariable String actionId) {
        return optimizationService.rollback(user, actionId);
    }
}
