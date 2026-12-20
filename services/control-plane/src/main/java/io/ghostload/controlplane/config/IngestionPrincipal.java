package io.ghostload.controlplane.config;

public record IngestionPrincipal(
        String credentialId,
        String organizationId,
        String projectId,
        String environmentId,
        String keyPrefix
) {}
