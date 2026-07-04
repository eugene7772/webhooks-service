package ru.highload.router.application.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ru.highload.router.application.config.EventRouterProperties;
import ru.highload.router.application.exception.PermanentRoutingException;
import ru.highload.router.application.exception.RetryableRoutingException;
import ru.highload.router.application.model.AuditEvent;
import ru.highload.router.application.model.DeadLetterEvent;
import ru.highload.router.application.model.RawWebhookEvent;
import ru.highload.router.application.model.RetryWebhookEvent;
import ru.highload.router.infrastructure.kafka.RouterTopicProperties;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RetryFailureHandlerTest {

    private static final Instant NOW = Instant.parse("2026-07-04T06:00:00Z");

    private EventPublisher eventPublisher;
    private RetryFailureHandler handler;
    private RawWebhookEvent rawEvent;

    @BeforeEach
    void setUp() {
        eventPublisher = mock(EventPublisher.class);
        EventRouterProperties properties = new EventRouterProperties(
                Duration.ofSeconds(5),
                "event-router",
                3,
                Duration.ofMinutes(1),
                Duration.ofMinutes(5),
                Duration.ofMinutes(30)
        );
        RouterTopicProperties topics = new RouterTopicProperties(
                "platform.route-config.v1",
                "raw.webhooks.v1",
                "audit.events.v1",
                "router.retry.1m.v1",
                "router.retry.5m.v1",
                "router.retry.30m.v1",
                "router.dlq.v1",
                "replay.commands.v1"
        );
        handler = new RetryFailureHandler(
                new FailureClassifier(),
                eventPublisher,
                properties,
                topics,
                Clock.fixed(NOW, ZoneOffset.UTC),
                new RouterMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );
        rawEvent = new RawWebhookEvent(
                UUID.randomUUID(),
                "generic-dev",
                "GENERIC",
                "evt-123",
                NOW,
                "corr-1",
                "{\"eventType\":\"test.created\"}",
                Map.of("sourceType", "GENERIC"),
                1
        );
    }

    @Test
    void publishesRetryEventAndRetryScheduledAuditForRetryableFailure() {
        handler.handleRoutingFailure(rawEvent, 0, new RetryableRoutingException("Kafka unavailable", new RuntimeException()));

        ArgumentCaptor<RetryWebhookEvent> retryCaptor = ArgumentCaptor.forClass(RetryWebhookEvent.class);
        verify(eventPublisher).publishRetryEvent(
                eq("router.retry.1m.v1"),
                eq("generic-dev:evt-123"),
                retryCaptor.capture()
        );
        assertThat(retryCaptor.getValue().attempt()).isEqualTo(1);
        assertThat(retryCaptor.getValue().notBefore()).isEqualTo(NOW.plus(Duration.ofMinutes(1)));

        ArgumentCaptor<AuditEvent> auditCaptor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(eventPublisher).publishAuditEvent(eq("generic-dev:evt-123"), auditCaptor.capture());
        assertThat(auditCaptor.getValue().status()).isEqualTo("RETRY_SCHEDULED");
        assertThat(auditCaptor.getValue().metadata()).containsEntry("retryTopic", "router.retry.1m.v1");
    }

    @Test
    void publishesDlqAndDlqAuditForPermanentFailure() {
        handler.handleRoutingFailure(rawEvent, 0, new PermanentRoutingException("Route not found"));

        ArgumentCaptor<DeadLetterEvent> dlqCaptor = ArgumentCaptor.forClass(DeadLetterEvent.class);
        verify(eventPublisher).publishDeadLetterEvent(eq("generic-dev:evt-123"), dlqCaptor.capture());
        assertThat(dlqCaptor.getValue().errorType()).isEqualTo("PermanentRoutingException");
        assertThat(dlqCaptor.getValue().metadata()).containsEntry("reason", "PERMANENT_ERROR");

        ArgumentCaptor<AuditEvent> auditCaptor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(eventPublisher).publishAuditEvent(eq("generic-dev:evt-123"), auditCaptor.capture());
        assertThat(auditCaptor.getValue().status()).isEqualTo("DLQ");
        assertThat(auditCaptor.getValue().metadata()).containsEntry("dlqTopic", "router.dlq.v1");
    }
}
