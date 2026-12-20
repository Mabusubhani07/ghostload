package io.ghostload.controlplane.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "ghostload")
public record GhostloadProperties(
        Jwt jwt,
        Credentials credentials,
        Detection detection,
        Cors cors
) {
    public record Jwt(String secret, String issuer, long ttlSeconds) {}
    public record Credentials(String pepper) {}
    public record Detection(long abandonedMinPostCancelMs, long observationWindowMs) {}
    public record Cors(List<String> allowedOrigins) {}
}
