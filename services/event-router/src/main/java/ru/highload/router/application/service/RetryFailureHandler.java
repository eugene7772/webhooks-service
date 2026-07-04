package ru.highload.router.application.service;

import org.springframework.stereotype.Service;
import ru.highload.router.application.config.EventRouterProperties;
import ru.highload.router.application.model.AuditEvent;
import ru.highload.router.application.model.DeadLetterEvent;
import ru.highload.router.application.model.RawWebhookEvent;
import ru.highload.router.application.model.RetryWebhookEvent;
import ru.highload.router.infrastructure.kafka.RouterTopicProperties;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class RetryFailureHandler {

    private final FailureClassifier failureClassifier;
    private final EventPublisher eventPublisher;
    private final EventRouterProperties properties;
    private final RouterTopicProperties topics;
    private final Clock clock;
    private final RouterMetrics metrics;

    public RetryFailureHandler(
            FailureClassifier failureClassifier,
            EventPublisher eventPublisher,
            EventRouterProperties properties,
            RouterTopicProperties topics,
            Clock clock,
            RouterMetrics metrics
    ) {
        this.failureClassifier = failureClassifier;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
        this.topics = topics;
        this.clock = clock;
        this.metrics = metrics;
    }

    public void handleRawPayloadFailure(String rawPayload, Throwable exception) {
        DeadLetterEvent deadLetterEvent = new DeadLetterEvent(
                UUID.randomUUID(),
                null,
                rawPayload,
                exception.getClass().getSimpleName(),
                safeMessage(exception),
                0,
                Instant.now(clock),
                Map.of("reason", "RAW_PAYLOAD_DESERIALIZATION_FAILED"),
                1
        );
        eventPublisher.publishDeadLetterEvent("invalid-raw-payload:" + deadLetterEvent.deadLetterId(), deadLetterEvent);
    }

    public void handleRoutingFailure(RawWebhookEvent event, int currentAttempt, Throwable exception) {
        if (!failureClassifier.isRetryable(exception) || currentAttempt >= properties.maxAttempts()) {
            publishDlq(event, currentAttempt, exception);
            return;
        }
        publishRetry(event, currentAttempt + 1, exception);
    }

    private void publishRetry(RawWebhookEvent event, int nextAttempt, Throwable exception) {
        Duration delay = retryDelay(nextAttempt);
        Instant notBefore = Instant.now(clock).plus(delay);
        String retryTopic = retryTopic(nextAttempt);
        RetryWebhookEvent retryEvent = new RetryWebhookEvent(
                UUID.randomUUID(),
                event,
                nextAttempt,
                notBefore,
                exception.getClass().getSimpleName(),
                safeMessage(exception),
                Map.of("retryTopic", retryTopic),
                event.schemaVersion()
        );

        String key = event.sourceKey() + ":" + event.externalEventId();
        eventPublisher.publishRetryEvent(retryTopic, key, retryEvent);
        metrics.incrementRetryScheduled(event.sourceKey(), retryTopic);
        publishStatus(event, "RETRY_SCHEDULED", Map.of(
                "attempt", Integer.toString(nextAttempt),
                "retryTopic", retryTopic,
                "notBefore", notBefore.toString(),
                "errorType", exception.getClass().getSimpleName(),
                "errorMessage", safeMessage(exception)
        ));
    }

    private void publishDlq(RawWebhookEvent event, int currentAttempt, Throwable exception) {
        DeadLetterEvent deadLetterEvent = new DeadLetterEvent(
                UUID.randomUUID(),
                event,
                null,
                exception.getClass().getSimpleName(),
                safeMessage(exception),
                currentAttempt,
                Instant.now(clock),
                Map.of("reason", failureClassifier.isRetryable(exception) ? "RETRIES_EXHAUSTED" : "PERMANENT_ERROR"),
                event.schemaVersion()
        );
        String key = event.sourceKey() + ":" + event.externalEventId();
        eventPublisher.publishDeadLetterEvent(key, deadLetterEvent);
        metrics.incrementDlq(event.sourceKey(), exception.getClass().getSimpleName());
        publishStatus(event, "DLQ", Map.of(
                "attempt", Integer.toString(currentAttempt),
                "dlqTopic", topics.routerDlq(),
                "errorType", exception.getClass().getSimpleName(),
                "errorMessage", safeMessage(exception)
        ));
    }

    private void publishStatus(RawWebhookEvent rawEvent, String status, Map<String, String> extraMetadata) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", rawEvent.sourceType());
        metadata.putAll(extraMetadata);
        AuditEvent auditEvent = new AuditEvent(
                rawEvent.eventId(),
                rawEvent.sourceKey(),
                rawEvent.externalEventId(),
                status,
                Instant.now(clock),
                rawEvent.correlationId(),
                rawEvent.payload(),
                metadata,
                rawEvent.schemaVersion()
        );
        eventPublisher.publishAuditEvent(rawEvent.sourceKey() + ":" + rawEvent.externalEventId(), auditEvent);
    }

    private Duration retryDelay(int attempt) {
        if (attempt <= 1) {
            return properties.retry1Delay();
        }
        if (attempt == 2) {
            return properties.retry2Delay();
        }
        return properties.retry3Delay();
    }

    private String retryTopic(int attempt) {
        if (attempt <= 1) {
            return topics.routerRetry1m();
        }
        if (attempt == 2) {
            return topics.routerRetry5m();
        }
        return topics.routerRetry30m();
    }

    private String safeMessage(Throwable exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
