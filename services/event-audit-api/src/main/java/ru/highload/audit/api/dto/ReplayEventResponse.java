package ru.highload.audit.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ReplayEventResponse(
        UUID eventId,
        UUID replayCommandId,
        String status,
        Instant requestedAt
) {
}
