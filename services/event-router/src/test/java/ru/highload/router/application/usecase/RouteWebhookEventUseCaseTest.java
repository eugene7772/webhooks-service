package ru.highload.router.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
import ru.highload.router.infrastructure.kafka.config.RouteConfigCache;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class RouteWebhookEventUseCaseTest {

    @Mock
    private EventPublisher eventPublisher;

    private RouteWebhookEventUseCase useCase;

    @BeforeEach
    void setUp() {
        RouteConfigCache cache = new RouteConfigCache();
        cache.put(new RouteConfig(
                UUID.fromString("33333333-3333-4333-8333-333333333333"),
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                "generic-dev",
                "test.*",
                "generic_events-dev1",
                "$.aggregateId",
                true,
                100,
                0
        ));
        cache.put(new RouteConfig(
                UUID.fromString("44444444-4444-4444-8444-444444444444"),
                UUID.fromString("22222222-2222-4222-8222-222222222222"),
                "telegram-prod",
                "telegram.update",
                "tg_updates-dev1",
                "$.message.chat.id",
                true,
                100,
                0
        ));
        JsonPathExtractor extractor = new JsonPathExtractor(new ObjectMapper());
        useCase = new RouteWebhookEventUseCase(
                new GenericNormalizer(extractor),
                new TelegramNormalizer(extractor),
                new RouteResolver(cache),
                extractor,
                eventPublisher,
                new RouterMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );
    }

    @Test
    void routesGenericWebhookEventToConfiguredTargetTopic() {
        UUID eventId = UUID.randomUUID();
        RawWebhookEvent rawEvent = new RawWebhookEvent(
                eventId,
                "generic-dev",
                "GENERIC",
                "evt-123",
                Instant.parse("2026-07-04T06:00:00Z"),
                "corr-1",
                """
                        {
                          "externalEventId": "evt-123",
                          "eventType": "test.created",
                          "occurredAt": "2026-07-04T06:00:00Z",
                          "aggregateId": "user-123",
                          "payload": {"message": "hello"}
                        }
                        """,
                Map.of("sourceType", "GENERIC"),
                1
        );

        useCase.route(rawEvent);

        verify(eventPublisher).publishTargetEvent(eq("generic_events-dev1"), eq("generic-dev:user-123"), any(NormalizedEvent.class));
        verify(eventPublisher, times(2)).publishAuditEvent(eq("generic-dev:evt-123"), any(AuditEvent.class));
    }

    @Test
    void routesTelegramWebhookEventToConfiguredTargetTopic() {
        UUID eventId = UUID.randomUUID();
        RawWebhookEvent rawEvent = new RawWebhookEvent(
                eventId,
                "telegram-prod",
                "TELEGRAM",
                "100001",
                Instant.parse("2026-07-04T06:00:00Z"),
                "corr-tg-1",
                """
                        {
                          "update_id": 100001,
                          "message": {
                            "message_id": 10,
                            "date": 1783144800,
                            "chat": {
                              "id": 123456789,
                              "type": "private"
                            },
                            "text": "hello"
                          }
                        }
                        """,
                Map.of("sourceType", "TELEGRAM"),
                1
        );

        useCase.route(rawEvent);

        verify(eventPublisher).publishTargetEvent(eq("tg_updates-dev1"), eq("telegram-prod:123456789"), any(NormalizedEvent.class));
        verify(eventPublisher, times(2)).publishAuditEvent(eq("telegram-prod:100001"), any(AuditEvent.class));
    }
}
