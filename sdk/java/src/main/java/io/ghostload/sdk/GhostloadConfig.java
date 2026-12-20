package io.ghostload.sdk;

import java.time.Duration;

public record GhostloadConfig(
        String endpointBaseUrl,
        String apiKey,
        String serviceName,
        int maxQueueSize,
        int maxBatchSize,
        Duration flushInterval,
        Duration httpTimeout
) {
    public static GhostloadConfig defaults(String endpointBaseUrl, String apiKey, String serviceName) {
        return new GhostloadConfig(
                endpointBaseUrl,
                apiKey,
                serviceName,
                4096,
                64,
                Duration.ofMillis(500),
                Duration.ofSeconds(3)
        );
    }
}
