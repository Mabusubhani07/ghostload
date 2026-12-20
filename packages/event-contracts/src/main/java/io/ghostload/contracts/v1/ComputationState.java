package io.ghostload.contracts.v1;

public enum ComputationState {
    CREATED,
    SCHEDULED,
    RUNNING,
    COMPLETED,
    CONSUMED,
    PARTIALLY_CONSUMED,
    CANCELLED,
    EXPIRED,
    INVALIDATED,
    DISCARDED,
    UNVERIFIED,
    UNKNOWN
}
