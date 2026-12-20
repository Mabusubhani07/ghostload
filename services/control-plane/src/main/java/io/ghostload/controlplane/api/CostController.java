package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.PricingModelEntity;
import io.ghostload.controlplane.service.CostIntelligenceEngine;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/costs")
public class CostController {

    private final CostIntelligenceEngine costEngine;

    public CostController(CostIntelligenceEngine costEngine) {
        this.costEngine = costEngine;
    }

    public record UpdatePricingRequest(
            String currency,
            double cpuPerCoreHour,
            double memoryPerGibHour,
            double storagePerGibMonth,
            double networkEgressPerGib,
            double dbQueryPerHour,
            double reclaimabilityFactor,
            String notes
    ) {}

    @GetMapping("/pricing")
    public PricingModelEntity getPricing(@AuthenticationPrincipal AuthenticatedUser user,
                                         @RequestParam String environmentId) {
        return costEngine.getOrDefaultPricing(user, environmentId);
    }

    @PutMapping("/pricing")
    public PricingModelEntity updatePricing(@AuthenticationPrincipal AuthenticatedUser user,
                                            @RequestParam String environmentId,
                                            @RequestBody UpdatePricingRequest req) {
        return costEngine.upsertPricing(user, environmentId, req.currency(), req.cpuPerCoreHour(),
                req.memoryPerGibHour(), req.storagePerGibMonth(), req.networkEgressPerGib(),
                req.dbQueryPerHour(), req.reclaimabilityFactor(), req.notes());
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(@AuthenticationPrincipal AuthenticatedUser user,
                                       @RequestParam String environmentId) {
        return costEngine.calculateCostSummary(user, environmentId);
    }
}
