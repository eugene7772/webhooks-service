package ru.highload.audit.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.highload.audit.application.service.AuditMetrics;
import ru.highload.audit.domain.model.ProcessingStatus;
import ru.highload.audit.infrastructure.kafka.audit.AuditEventMessage;
import ru.highload.audit.infrastructure.persistence.WebhookEventEntity;
import ru.highload.audit.infrastructure.persistence.WebhookEventRepository;
import ru.highload.audit.infrastructure.persistence.WebhookSourceEntity;
import ru.highload.audit.infrastructure.persistence.WebhookSourceRepository;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditEventHandlerTest {

    @Mock
    private WebhookSourceRepository sourceRepository;

    @Mock
    private WebhookEventRepository eventRepository;

    @Test
    void createsAcceptedEventFromAuditMessage() {
        UUID sourceId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        WebhookSourceEntity source = mock(WebhookSourceEntity.class);
        when(source.getId()).thenReturn(sourceId);
        when(sourceRepository.findBySourceKey("generic-dev")).thenReturn(Optional.of(source));
        when(eventRepository.findBySourceIdAndExternalEventId(sourceId, "evt-123")).thenReturn(Optional.empty());

        AuditEventHandler handler = new AuditEventHandler(
                sourceRepository,
                eventRepository,
                new ObjectMapper(),
                new AuditMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );
        AuditEventMessage message = new AuditEventMessage(
                eventId,
                "generic-dev",
                "evt-123",
                "ACCEPTED",
                Instant.parse("2026-07-04T06:00:00Z"),
                "corr-1",
                "{\"externalEventId\":\"evt-123\"}",
                Map.of("sourceType", "GENERIC"),
                1
        );

        handler.handle(message);

        ArgumentCaptor<WebhookEventEntity> captor = ArgumentCaptor.forClass(WebhookEventEntity.class);
        verify(eventRepository).save(captor.capture());
        WebhookEventEntity saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(eventId);
        assertThat(saved.getExternalEventId()).isEqualTo("evt-123");
        assertThat(saved.getCorrelationId()).isEqualTo("corr-1");
        assertThat(saved.getStatus()).isEqualTo(ProcessingStatus.ACCEPTED);
        assertThat(saved.getPayload()).isEqualTo("{\"externalEventId\":\"evt-123\"}");
        verify(eventRepository).findBySourceIdAndExternalEventId(eq(sourceId), eq("evt-123"));
    }

    @Test
    void updatesEventTypeForExistingEventWhenRouterPublishesRoutedStatus() {
        UUID sourceId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        WebhookSourceEntity source = mock(WebhookSourceEntity.class);
        when(source.getId()).thenReturn(sourceId);
        when(sourceRepository.findBySourceKey("generic-dev")).thenReturn(Optional.of(source));

        WebhookEventEntity existing = new WebhookEventEntity(
                eventId,
                source,
                "evt-123",
                null,
                "corr-1",
                null,
                Instant.parse("2026-07-04T06:00:00Z"),
                ProcessingStatus.ACCEPTED,
                1,
                "{\"externalEventId\":\"evt-123\"}",
                "{}"
        );
        when(eventRepository.findBySourceIdAndExternalEventId(sourceId, "evt-123")).thenReturn(Optional.of(existing));

        AuditEventHandler handler = new AuditEventHandler(
                sourceRepository,
                eventRepository,
                new ObjectMapper(),
                new AuditMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );
        AuditEventMessage message = new AuditEventMessage(
                eventId,
                "generic-dev",
                "evt-123",
                "ROUTED",
                Instant.parse("2026-07-04T06:00:01Z"),
                "corr-1",
                "{\"externalEventId\":\"evt-123\",\"eventType\":\"test.created\"}",
                Map.of("eventType", "test.created", "targetTopic", "generic_events-dev1"),
                1
        );

        handler.handle(message);

        assertThat(existing.getStatus()).isEqualTo(ProcessingStatus.ROUTED);
        assertThat(existing.getEventType()).isEqualTo("test.created");
        assertThat(existing.getPayload()).contains("test.created");
        verify(eventRepository).save(existing);
    }
}
