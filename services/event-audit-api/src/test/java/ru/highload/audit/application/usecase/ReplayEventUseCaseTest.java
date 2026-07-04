package ru.highload.audit.application.usecase;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import ru.highload.audit.application.service.AuditMetrics;
import ru.highload.audit.api.dto.ReplayEventResponse;
import ru.highload.audit.domain.model.ProcessingStatus;
import ru.highload.audit.infrastructure.kafka.config.ConfigTopicProperties;
import ru.highload.audit.infrastructure.persistence.WebhookEventEntity;
import ru.highload.audit.infrastructure.persistence.WebhookEventRepository;
import ru.highload.audit.infrastructure.persistence.WebhookSourceEntity;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReplayEventUseCaseTest {

    @Test
    void publishesReplayCommandAndMarksEventAsReplayRequested() {
        WebhookEventRepository eventRepository = mock(WebhookEventRepository.class);
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        WebhookSourceEntity source = mock(WebhookSourceEntity.class);
        when(source.getSourceKey()).thenReturn("generic-dev");
        when(source.getSourceType()).thenReturn(ru.highload.audit.domain.model.SourceType.GENERIC);

        UUID eventId = UUID.randomUUID();
        WebhookEventEntity event = new WebhookEventEntity(
                eventId,
                source,
                "evt-123",
                "test.created",
                "corr-1",
                null,
                Instant.parse("2026-07-04T06:00:00Z"),
                ProcessingStatus.DLQ,
                1,
                "{\"externalEventId\":\"evt-123\",\"eventType\":\"test.created\"}",
                "{}"
        );
        when(eventRepository.findWithSourceById(eventId)).thenReturn(Optional.of(event));
        when(kafkaTemplate.send(eq("replay.commands.v1"), eq("generic-dev:evt-123"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        ReplayEventUseCase useCase = new ReplayEventUseCase(
                eventRepository,
                kafkaTemplate,
                new ObjectMapper().findAndRegisterModules(),
                new ConfigTopicProperties("platform.source-config.v1", "platform.route-config.v1", "audit.events.v1", "replay.commands.v1"),
                new AuditMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );

        ReplayEventResponse response = useCase.requestReplay(eventId);

        assertThat(response.eventId()).isEqualTo(eventId);
        assertThat(response.status()).isEqualTo("REPLAY_REQUESTED");
        assertThat(event.getStatus()).isEqualTo(ProcessingStatus.REPLAY_REQUESTED);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq("replay.commands.v1"), eq("generic-dev:evt-123"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).contains("\"sourceKey\":\"generic-dev\"");
        assertThat(payloadCaptor.getValue()).contains("\"externalEventId\":\"evt-123\"");
        verify(eventRepository).save(event);
    }
}
