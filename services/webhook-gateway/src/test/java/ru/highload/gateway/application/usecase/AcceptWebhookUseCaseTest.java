package ru.highload.gateway.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcceptWebhookUseCaseTest {

    @Mock
    private DeduplicationService deduplicationService;

    @Mock
    private WebhookEventPublisher eventPublisher;

    @Mock
    private SecretProvider secretProvider;

    private SourceConfigCache sourceConfigCache;
    private AcceptWebhookUseCase useCase;

    @BeforeEach
    void setUp() {
        sourceConfigCache = new SourceConfigCache();
        sourceConfigCache.put(new SourceConfig(
                UUID.fromString("11111111-1111-4111-8111-111111111111"),
                "generic-dev",
                "Generic Dev Source",
                true,
                "GENERIC",
                "NONE",
                null,
                null,
                null,
                100,
                1024,
                "$.externalEventId",
                0
        ));

        useCase = new AcceptWebhookUseCase(
                sourceConfigCache,
                new JsonPathExtractor(new ObjectMapper()),
                deduplicationService,
                eventPublisher,
                new GatewayMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry()),
                secretProvider
        );
    }

    @Test
    void acceptsNewWebhookAndPublishesRawAndAuditEvents() {
        String body = """
                {
                  "externalEventId": "evt-123",
                  "eventType": "test.created",
                  "payload": {"message": "hello"}
                }
                """;
        when(deduplicationService.reserve(eq("generic-dev"), eq("evt-123"), any(UUID.class), eq("corr-1")))
                .thenReturn(DeduplicationDecision.newReservation());

        AcceptedWebhook result = useCase.accept("generic-dev", body, Map.of("x-correlation-id", "corr-1"));

        assertThat(result.duplicate()).isFalse();
        assertThat(result.correlationId()).isEqualTo("corr-1");
        verify(eventPublisher).publishRawEvent(eq("generic-dev:evt-123"), any(RawWebhookEvent.class));
        verify(eventPublisher).publishAcceptedAuditEvent(eq("generic-dev:evt-123"), any(AuditEvent.class));
        verify(deduplicationService).markPublished(eq("generic-dev"), eq("evt-123"), any(UUID.class));
    }

    @Test
    void returnsAcceptedForDuplicateWithoutPublishingToKafka() {
        String body = """
                {
                  "externalEventId": "evt-123"
                }
                """;
        when(deduplicationService.reserve(eq("generic-dev"), eq("evt-123"), any(UUID.class), any()))
                .thenReturn(DeduplicationDecision.existingDuplicate());

        AcceptedWebhook result = useCase.accept("generic-dev", body, Map.of());

        assertThat(result.duplicate()).isTrue();
        verify(eventPublisher, never()).publishRawEvent(any(), any());
        verify(eventPublisher, never()).publishAcceptedAuditEvent(any(), any());
        verify(deduplicationService, never()).markPublished(any(), any(), any());
    }

    @Test
    void rejectsPayloadLargerThanSourceLimit() {
        String body = """
                {
                  "externalEventId": "evt-123",
                  "payload": "%s"
                }
                """.formatted("x".repeat(2_000));

        assertThatThrownBy(() -> useCase.accept("generic-dev", body, Map.of()))
                .isInstanceOf(WebhookException.class)
                .hasMessageContaining("Payload size exceeds source limit");

        verify(eventPublisher, never()).publishRawEvent(any(), any());
    }

    @Test
    void acceptsTelegramWebhookWithConfiguredCustomHeaderSecret() {
        sourceConfigCache.put(new SourceConfig(
                UUID.fromString("22222222-2222-4222-8222-222222222222"),
                "telegram-prod",
                "Telegram Production Bot",
                true,
                "TELEGRAM",
                "CUSTOM_HEADER",
                "X-Telegram-Bot-Api-Secret-Token",
                null,
                "TELEGRAM_PROD_WEBHOOK_SECRET",
                300,
                1024,
                "$.update_id",
                0
        ));
        String body = """
                {
                  "update_id": 100001,
                  "message": {
                    "message_id": 10,
                    "date": 1783144800,
                    "chat": {"id": 123456789, "type": "private"},
                    "text": "hello"
                  }
                }
                """;
        when(secretProvider.getSecret("TELEGRAM_PROD_WEBHOOK_SECRET")).thenReturn(java.util.Optional.of("tg-secret"));
        when(deduplicationService.reserve(eq("telegram-prod"), eq("100001"), any(UUID.class), eq("corr-tg-1")))
                .thenReturn(DeduplicationDecision.newReservation());

        AcceptedWebhook result = useCase.accept(
                "telegram-prod",
                body,
                Map.of(
                        "x-correlation-id", "corr-tg-1",
                        "x-telegram-bot-api-secret-token", "tg-secret"
                )
        );

        assertThat(result.duplicate()).isFalse();
        assertThat(result.correlationId()).isEqualTo("corr-tg-1");
        verify(eventPublisher).publishRawEvent(eq("telegram-prod:100001"), any(RawWebhookEvent.class));
        verify(eventPublisher).publishAcceptedAuditEvent(eq("telegram-prod:100001"), any(AuditEvent.class));
    }
}
