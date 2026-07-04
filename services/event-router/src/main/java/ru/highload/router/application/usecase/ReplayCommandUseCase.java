package ru.highload.router.application.usecase;

import org.springframework.stereotype.Service;
import ru.highload.router.application.model.AuditEvent;
import ru.highload.router.application.model.RawWebhookEvent;
import ru.highload.router.application.model.ReplayCommand;
import ru.highload.router.application.service.EventPublisher;
import ru.highload.router.application.service.RouterMetrics;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ReplayCommandUseCase {

    private final EventPublisher eventPublisher;
    private final RouterMetrics metrics;

    public ReplayCommandUseCase(EventPublisher eventPublisher, RouterMetrics metrics) {
        this.eventPublisher = eventPublisher;
        this.metrics = metrics;
    }

    public void replay(ReplayCommand command) {
        metrics.incrementReplayCommand(command.sourceKey());
        String key = command.sourceKey() + ":" + command.externalEventId();
        RawWebhookEvent rawEvent = new RawWebhookEvent(
                command.originalEventId(),
                command.sourceKey(),
                command.sourceType(),
                command.externalEventId(),
                Instant.now(),
                command.correlationId(),
                command.payload(),
                rawMetadata(command),
                command.schemaVersion()
        );

        eventPublisher.publishRawEvent(key, rawEvent);
        eventPublisher.publishAuditEvent(key, replayedAuditEvent(command));
        metrics.incrementReplayedEvent(command.sourceKey());
    }

    private Map<String, String> rawMetadata(ReplayCommand command) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", command.sourceType());
        metadata.put("replay", "true");
        metadata.put("replayCommandId", command.replayCommandId().toString());
        metadata.put("replayAttempt", Integer.toString(command.replayAttempt()));
        return metadata;
    }

    private AuditEvent replayedAuditEvent(ReplayCommand command) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("sourceType", command.sourceType());
        metadata.put("replay", "true");
        metadata.put("replayCommandId", command.replayCommandId().toString());
        metadata.put("replayAttempt", Integer.toString(command.replayAttempt()));

        return new AuditEvent(
                command.originalEventId(),
                command.sourceKey(),
                command.externalEventId(),
                "REPLAYED",
                Instant.now(),
                command.correlationId(),
                command.payload(),
                metadata,
                command.schemaVersion()
        );
    }
}
