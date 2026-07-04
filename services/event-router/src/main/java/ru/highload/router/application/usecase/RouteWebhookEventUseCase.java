package ru.highload.router.application.usecase;

import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;
import ru.highload.router.application.exception.PermanentRoutingException;
import ru.highload.router.application.model.AuditEvent;
import ru.highload.router.application.model.NormalizedEvent;
import ru.highload.router.application.model.RawWebhookEvent;
import ru.highload.router.application.service.EventPublisher;
import ru.highload.router.application.service.GenericNormalizer;
import ru.highload.router.application.service.JsonPathExtractor;
import ru.highload.router.application.service.RouteResolver;
import ru.highload.router.application.service.RouterMetrics;
import ru.highload.router.application.service.TelegramNormalizer;
import ru.highload.router.infrastructure.kafka.config.RouteConfig;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class RouteWebhookEventUseCase {

    private final GenericNormalizer genericNormalizer;
    private final TelegramNormalizer telegramNormalizer;
    private final RouteResolver routeResolver;
    private final JsonPathExtractor jsonPathExtractor;
    private final EventPublisher eventPublisher;
    private final RouterMetrics metrics;

    public RouteWebhookEventUseCase(
            GenericNormalizer genericNormalizer,
            TelegramNormalizer telegramNormalizer,
            RouteResolver routeResolver,
            JsonPathExtractor jsonPathExtractor,
            EventPublisher eventPublisher,
            RouterMetrics metrics
    ) {
        this.genericNormalizer = genericNormalizer;
        this.telegramNormalizer = telegramNormalizer;
        this.routeResolver = routeResolver;
        this.jsonPathExtractor = jsonPathExtractor;
        this.eventPublisher = eventPublisher;
        this.metrics = metrics;
    }

    public void route(RawWebhookEvent rawEvent) {
        Timer.Sample sample = metrics.startTimer();
        String eventType = null;
        try {
            publishStatus(rawEvent, "ROUTING", null);
            NormalizedEvent normalizedEvent = normalize(rawEvent);
            eventType = normalizedEvent.eventType();
            RouteConfig route = routeResolver.resolve(normalizedEvent);
            String partitionKey = partitionKey(route, normalizedEvent);
            eventPublisher.publishTargetEvent(route.targetTopic(), partitionKey, normalizedEvent);
            publishStatus(rawEvent, "ROUTED", routedMetadata(route, normalizedEvent));
            metrics.incrementRouted(rawEvent.sourceKey(), normalizedEvent.eventType());
            metrics.recordProcessingDuration(sample, rawEvent.sourceKey(), normalizedEvent.eventType(), "routed");
        } catch (RuntimeException exception) {
            if (exception instanceof IllegalArgumentException || exception instanceof PermanentRoutingException) {
                metrics.incrementNormalizationFailure(rawEvent.sourceKey(), exception.getClass().getSimpleName());
            }
            metrics.recordProcessingDuration(sample, rawEvent.sourceKey(), eventType, "failed");
            throw exception;
        }
    }

    private NormalizedEvent normalize(RawWebhookEvent rawEvent) {
        if (genericNormalizer.supports(rawEvent)) {
            return genericNormalizer.normalize(rawEvent);
        }
        if (telegramNormalizer.supports(rawEvent)) {
            return telegramNormalizer.normalize(rawEvent);
        }
        throw new PermanentRoutingException("Unsupported sourceType: " + rawEvent.sourceType());
    }

    private String partitionKey(RouteConfig route, NormalizedEvent event) {
        String configuredKey = jsonPathExtractor.optionalString(event.payload(), route.partitionKeyJsonPath());
        if (configuredKey != null && !configuredKey.isBlank()) {
            return event.sourceKey() + ":" + configuredKey;
        }
        return event.sourceKey() + ":" + event.externalEventId();
    }

    private void publishStatus(RawWebhookEvent rawEvent, String status, Map<String, String> extraMetadata) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", rawEvent.sourceType());
        if (extraMetadata != null) {
            metadata.putAll(extraMetadata);
        }
        AuditEvent auditEvent = new AuditEvent(
                rawEvent.eventId(),
                rawEvent.sourceKey(),
                rawEvent.externalEventId(),
                status,
                Instant.now(),
                rawEvent.correlationId(),
                rawEvent.payload(),
                metadata,
                rawEvent.schemaVersion()
        );
        eventPublisher.publishAuditEvent(rawEvent.sourceKey() + ":" + rawEvent.externalEventId(), auditEvent);
    }

    private Map<String, String> routedMetadata(RouteConfig route, NormalizedEvent event) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("eventType", event.eventType());
        metadata.put("targetTopic", route.targetTopic());
        metadata.put("routeId", route.id().toString());
        return metadata;
    }
}
