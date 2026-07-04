package ru.highload.router.application.usecase;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ru.highload.router.application.model.AuditEvent;
import ru.highload.router.application.model.RawWebhookEvent;
import ru.highload.router.application.model.ReplayCommand;
import ru.highload.router.application.service.EventPublisher;
import ru.highload.router.application.service.RouterMetrics;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ReplayCommandUseCaseTest {

    @Test
    void publishesRawEventAndReplayedAuditEvent() {
        EventPublisher eventPublisher = mock(EventPublisher.class);
        ReplayCommandUseCase useCase = new ReplayCommandUseCase(
                eventPublisher,
                new RouterMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );
        UUID eventId = UUID.randomUUID();
        UUID replayCommandId = UUID.randomUUID();

        ReplayCommand command = new ReplayCommand(
                replayCommandId,
                eventId,
                "generic-dev",
                "GENERIC",
                "evt-123",
                Instant.parse("2026-07-04T06:00:00Z"),
                "corr-1",
                "{\"externalEventId\":\"evt-123\",\"eventType\":\"test.created\"}",
                1,
                Instant.parse("2026-07-04T06:05:00Z"),
                Map.of("reason", "manual-replay"),
                1
        );

        useCase.replay(command);

        ArgumentCaptor<RawWebhookEvent> rawCaptor = ArgumentCaptor.forClass(RawWebhookEvent.class);
        verify(eventPublisher).publishRawEvent(eq("generic-dev:evt-123"), rawCaptor.capture());
        assertThat(rawCaptor.getValue().eventId()).isEqualTo(eventId);
        assertThat(rawCaptor.getValue().metadata()).containsEntry("replay", "true");
        assertThat(rawCaptor.getValue().metadata()).containsEntry("replayCommandId", replayCommandId.toString());

        ArgumentCaptor<AuditEvent> auditCaptor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(eventPublisher).publishAuditEvent(eq("generic-dev:evt-123"), auditCaptor.capture());
        assertThat(auditCaptor.getValue().status()).isEqualTo("REPLAYED");
        assertThat(auditCaptor.getValue().metadata()).containsEntry("replay", "true");
    }
}
