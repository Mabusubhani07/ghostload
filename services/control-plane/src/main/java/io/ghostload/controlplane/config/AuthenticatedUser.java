package io.ghostload.controlplane.config;

public record AuthenticatedUser(
        String userId,
        String email,
        String fullName
) {}
