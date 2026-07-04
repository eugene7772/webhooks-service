package ru.highload.gateway.application.model;

import java.util.UUID;

public record AcceptedWebhook(
        UUID eventId,
        String correlationId,
        boolean duplicate
) {
}
