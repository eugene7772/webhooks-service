package ru.highload.audit.domain.model;

public enum ProcessingStatus {
    ACCEPTED,
    ROUTING,
    ROUTED,
    RETRY_SCHEDULED,
    DLQ,
    REPLAY_REQUESTED,
    REPLAYED,
    FAILED
}
