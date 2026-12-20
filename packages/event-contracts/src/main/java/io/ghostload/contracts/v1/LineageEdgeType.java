package io.ghostload.contracts.v1;

public enum LineageEdgeType {
    TRIGGERED,
    CALLED,
    PRODUCED,
    CONSUMED,
    DEPENDS_ON,
    RETRIED,
    CANCELLED,
    INVALIDATED,
    EXPIRED,
    COMPLETED,
    DISCARDED,
    COMPENSATED
}
