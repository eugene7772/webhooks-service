package ru.highload.router.application.service;

import org.springframework.stereotype.Component;
import ru.highload.router.application.model.NormalizedEvent;
import ru.highload.router.application.model.RawWebhookEvent;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class GenericNormalizer {

    private final JsonPathExtractor jsonPathExtractor;

    public GenericNormalizer(JsonPathExtractor jsonPathExtractor) {
        this.jsonPathExtractor = jsonPathExtractor;
    }

    public boolean supports(RawWebhookEvent event) {
        return "GENERIC".equals(event.sourceType());
    }

    public NormalizedEvent normalize(RawWebhookEvent event) {
        String eventType = jsonPathExtractor.requiredString(event.payload(), "$.eventType");
        String aggregateId = jsonPathExtractor.optionalString(event.payload(), "$.aggregateId");
        String occurredAtValue = jsonPathExtractor.optionalString(event.payload(), "$.occurredAt");
        Instant occurredAt = occurredAtValue == null ? null : Instant.parse(occurredAtValue);

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", event.sourceType());
        metadata.put("normalizer", "GenericNormalizer");

        return new NormalizedEvent(
                event.eventId(),
                event.sourceType(),
                event.sourceKey(),
                event.externalEventId(),
                eventType,
                occurredAt,
                event.receivedAt(),
                event.correlationId(),
                aggregateId,
                event.payload(),
                metadata,
                event.schemaVersion()
        );
    }
}
