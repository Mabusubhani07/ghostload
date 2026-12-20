package io.ghostload.controlplane.api;

import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.service.TopologyService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class TopologyController {

    private final TopologyService topologyService;

    public TopologyController(TopologyService topologyService) {
        this.topologyService = topologyService;
    }

    @GetMapping("/topology")
    public Map<String, Object> topology(@AuthenticationPrincipal AuthenticatedUser user,
                                        @RequestParam String environmentId) {
        return topologyService.getObservedTopology(user, environmentId);
    }

    @GetMapping("/services/profiles")
    public List<Map<String, Object>> serviceProfiles(@AuthenticationPrincipal AuthenticatedUser user,
                                                     @RequestParam String environmentId) {
        return topologyService.getServiceProfiles(user, environmentId);
    }
}
