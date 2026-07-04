package ru.highload.gateway.application.usecase;

import io.micrometer.core.instrument.Timer;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.highload.gateway.application.exception.WebhookException;
import ru.highload.gateway.application.model.AcceptedWebhook;
import ru.highload.gateway.application.model.AuditEvent;
import ru.highload.gateway.application.model.DeduplicationDecision;
import ru.highload.gateway.application.model.RawWebhookEvent;
import ru.highload.gateway.application.service.DeduplicationService;
import ru.highload.gateway.application.service.GatewayMetrics;
import ru.highload.gateway.application.service.JsonPathExtractor;
import ru.highload.gateway.application.service.SecretProvider;
import ru.highload.gateway.application.service.WebhookEventPublisher;
import ru.highload.gateway.infrastructure.kafka.config.SourceConfig;
import ru.highload.gateway.infrastructure.kafka.config.SourceConfigCache;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AcceptWebhookUseCase {

    private static final int SCHEMA_VERSION = 1;
    private static final String CORRELATION_ID_HEADER = "X-Correlation-ID";

    private final SourceConfigCache sourceConfigCache;
    private final JsonPathExtractor jsonPathExtractor;
    private final DeduplicationService deduplicationService;
    private final WebhookEventPublisher eventPublisher;
    private final GatewayMetrics metrics;
    private final SecretProvider secretProvider;

    public AcceptWebhookUseCase(
            SourceConfigCache sourceConfigCache,
            JsonPathExtractor jsonPathExtractor,
            DeduplicationService deduplicationService,
            WebhookEventPublisher eventPublisher,
            GatewayMetrics metrics,
            SecretProvider secretProvider
    ) {
        this.sourceConfigCache = sourceConfigCache;
        this.jsonPathExtractor = jsonPathExtractor;
        this.deduplicationService = deduplicationService;
        this.eventPublisher = eventPublisher;
        this.metrics = metrics;
        this.secretProvider = secretProvider;
    }

    public AcceptedWebhook accept(String sourceKey, String body, Map<String, String> headers) {
        Timer.Sample sample = metrics.startTimer();
        metrics.incrementRequest(sourceKey, "received");
        try {
            AcceptedWebhook accepted = doAccept(sourceKey, body, headers);
            metrics.incrementAccepted(sourceKey);
            if (accepted.duplicate()) {
                metrics.incrementDuplicate(sourceKey);
            }
            metrics.recordRequestDuration(sample, sourceKey, accepted.duplicate() ? "duplicate" : "accepted");
            return accepted;
        } catch (WebhookException exception) {
            metrics.incrementRejected(sourceKey, exception.getStatus().value());
            metrics.recordRequestDuration(sample, sourceKey, "rejected");
            throw exception;
        } catch (RuntimeException exception) {
            metrics.incrementRejected(sourceKey, HttpStatus.INTERNAL_SERVER_ERROR.value());
            metrics.recordRequestDuration(sample, sourceKey, "failed");
            throw exception;
        } finally {
            MDC.clear();
        }
    }

    private AcceptedWebhook doAccept(String sourceKey, String body, Map<String, String> headers) {
        SourceConfig sourceConfig = sourceConfigCache.findBySourceKey(sourceKey)
                .orElseThrow(() -> new WebhookException(HttpStatus.NOT_FOUND, "Unknown webhook source: " + sourceKey));

        if (!sourceConfig.enabled()) {
            throw new WebhookException(HttpStatus.FORBIDDEN, "Webhook source is disabled: " + sourceKey);
        }

        metrics.recordPayloadSize(sourceKey, body.getBytes(StandardCharsets.UTF_8).length);
        validatePayloadSize(body, sourceConfig);
        authenticate(sourceConfig, body, headers);

        String externalEventId = extractExternalEventId(body, sourceConfig);
        UUID eventId = UUID.randomUUID();
        String correlationId = headers.getOrDefault(CORRELATION_ID_HEADER.toLowerCase(), UUID.randomUUID().toString());
        MDC.put("correlationId", correlationId);
        MDC.put("eventId", eventId.toString());
        MDC.put("sourceKey", sourceKey);
        MDC.put("externalEventId", externalEventId);
        Instant receivedAt = Instant.now();

        DeduplicationDecision decision = deduplicationService.reserve(sourceKey, externalEventId, eventId, correlationId);
        if (decision.duplicate()) {
            return new AcceptedWebhook(eventId, correlationId, true);
        }

        String kafkaKey = sourceKey + ":" + externalEventId;
        RawWebhookEvent rawEvent = new RawWebhookEvent(
                eventId,
                sourceKey,
                sourceConfig.sourceType(),
                externalEventId,
                receivedAt,
                correlationId,
                body,
                metadata(sourceConfig, decision),
                SCHEMA_VERSION
        );

        AuditEvent acceptedAuditEvent = new AuditEvent(
                eventId,
                sourceKey,
                externalEventId,
                "ACCEPTED",
                receivedAt,
                correlationId,
                body,
                metadata(sourceConfig, decision),
                SCHEMA_VERSION
        );

        try {
            eventPublisher.publishRawEvent(kafkaKey, rawEvent);
            eventPublisher.publishAcceptedAuditEvent(kafkaKey, acceptedAuditEvent);
            if (!decision.degraded()) {
                deduplicationService.markPublished(sourceKey, externalEventId, eventId);
            }
            return new AcceptedWebhook(eventId, correlationId, false);
        } catch (RuntimeException exception) {
            metrics.incrementPublishFailure(sourceKey);
            if (decision.reserved()) {
                deduplicationService.release(sourceKey, externalEventId);
            }
            throw new WebhookException(HttpStatus.SERVICE_UNAVAILABLE, "Failed to publish webhook event");
        }
    }

    private void validatePayloadSize(String body, SourceConfig sourceConfig) {
        int payloadBytes = body.getBytes(StandardCharsets.UTF_8).length;
        if (payloadBytes > sourceConfig.maxPayloadBytes()) {
            throw new WebhookException(HttpStatus.PAYLOAD_TOO_LARGE, "Payload size exceeds source limit");
        }
    }

    private void authenticate(SourceConfig sourceConfig, String body, Map<String, String> headers) {
        switch (sourceConfig.authType()) {
            case "NONE" -> {
            }
            case "API_KEY" -> requireSecretHeader(sourceConfig, headers, "x-api-key");
            case "CUSTOM_HEADER" -> requireSecretHeader(sourceConfig, headers, sourceConfig.authHeaderName());
            case "PAYLOAD_SECRET" -> requirePayloadSecret(sourceConfig, body);
            default -> throw new WebhookException(HttpStatus.FORBIDDEN, "Unsupported auth type: " + sourceConfig.authType());
        }
    }

    private void requireSecretHeader(SourceConfig sourceConfig, Map<String, String> headers, String headerName) {
        if (headerName == null || headerName.isBlank()) {
            throw new WebhookException(HttpStatus.FORBIDDEN, "Auth header is not configured");
        }
        String actual = headers.get(headerName.toLowerCase());
        String expected = requiredSecret(sourceConfig);
        if (actual == null || actual.isBlank()) {
            throw new WebhookException(HttpStatus.UNAUTHORIZED, "Credentials are missing");
        }
        if (!expected.equals(actual)) {
            throw new WebhookException(HttpStatus.FORBIDDEN, "Credentials are invalid");
        }
    }

    private void requirePayloadSecret(SourceConfig sourceConfig, String body) {
        String jsonPath = sourceConfig.authPayloadJsonPath();
        if (jsonPath == null || jsonPath.isBlank()) {
            throw new WebhookException(HttpStatus.FORBIDDEN, "Payload auth path is not configured");
        }
        String actual;
        try {
            actual = jsonPathExtractor.requiredString(body, jsonPath);
        } catch (IllegalArgumentException exception) {
            throw new WebhookException(HttpStatus.UNAUTHORIZED, "Credentials are missing");
        }
        String expected = requiredSecret(sourceConfig);
        if (!expected.equals(actual)) {
            throw new WebhookException(HttpStatus.FORBIDDEN, "Credentials are invalid");
        }
    }

    private String requiredSecret(SourceConfig sourceConfig) {
        String reference = sourceConfig.secretReference();
        if (reference == null || reference.isBlank()) {
            throw new WebhookException(HttpStatus.FORBIDDEN, "Secret reference is not configured");
        }
        return secretProvider.getSecret(reference)
                .orElseThrow(() -> new WebhookException(HttpStatus.SERVICE_UNAVAILABLE, "Secret is not available"));
    }

    private String extractExternalEventId(String body, SourceConfig sourceConfig) {
        try {
            return jsonPathExtractor.requiredString(body, sourceConfig.externalIdJsonPath());
        } catch (IllegalArgumentException exception) {
            throw new WebhookException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
    }

    private Map<String, String> metadata(SourceConfig sourceConfig, DeduplicationDecision decision) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", sourceConfig.sourceType());
        metadata.put("deduplication", decision.degraded() ? "SKIPPED_REDIS_UNAVAILABLE" : "APPLIED");
        return metadata;
    }
}
