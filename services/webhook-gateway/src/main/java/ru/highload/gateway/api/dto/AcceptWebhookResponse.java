package ru.highload.gateway.api.dto;

import java.util.UUID;

public record AcceptWebhookResponse(
        UUID eventId,
        String correlationId,
        String status,
        boolean duplicate
) {
}
