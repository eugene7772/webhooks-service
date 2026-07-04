package ru.highload.audit.application.usecase;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.highload.audit.api.dto.ReplayEventResponse;
import ru.highload.audit.application.service.AuditMetrics;
import ru.highload.audit.domain.model.ProcessingStatus;
import ru.highload.audit.infrastructure.kafka.config.ConfigTopicProperties;
import ru.highload.audit.infrastructure.kafka.replay.ReplayCommandMessage;
import ru.highload.audit.infrastructure.persistence.WebhookEventEntity;
import ru.highload.audit.infrastructure.persistence.WebhookEventRepository;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class ReplayEventUseCase {

    private final WebhookEventRepository eventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final ConfigTopicProperties topics;
    private final AuditMetrics metrics;

    public ReplayEventUseCase(
            WebhookEventRepository eventRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            ConfigTopicProperties topics,
            AuditMetrics metrics
    ) {
        this.eventRepository = eventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topics = topics;
        this.metrics = metrics;
    }

    @Transactional
    public ReplayEventResponse requestReplay(UUID eventId) {
        WebhookEventEntity event = eventRepository.findWithSourceById(eventId)
                .orElseThrow(() -> new ConfigurationNotFoundException("Event not found: " + eventId));

        if (event.getPayload() == null || event.getPayload().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Event payload is not available for replay");
        }

        UUID replayCommandId = UUID.randomUUID();
        Instant requestedAt = Instant.now();
        ReplayCommandMessage command = new ReplayCommandMessage(
                replayCommandId,
                event.getId(),
                event.getSource().getSourceKey(),
                event.getSource().getSourceType().name(),
                event.getExternalEventId(),
                event.getReceivedAt(),
                event.getCorrelationId(),
                event.getPayload(),
                1,
                requestedAt,
                Map.of("requestedBy", "audit-api", "reason", "manual-replay"),
                event.getSchemaVersion()
        );

        try {
            publish(command);
            event.applyStatus(
                    ProcessingStatus.REPLAY_REQUESTED,
                    requestedAt,
                    event.getEventType(),
                    event.getPayload(),
                    toJson(command.metadata())
            );
            eventRepository.save(event);
            metrics.incrementReplayRequest("published");
        } catch (RuntimeException exception) {
            metrics.incrementReplayRequest("failed");
            throw exception;
        }

        return new ReplayEventResponse(event.getId(), replayCommandId, ProcessingStatus.REPLAY_REQUESTED.name(), requestedAt);
    }

    private void publish(ReplayCommandMessage command) {
        try {
            kafkaTemplate.send(
                            topics.replayCommands(),
                            command.sourceKey() + ":" + command.externalEventId(),
                            toJson(command)
                    )
                    .get(5, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to publish replay command", exception);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Failed to serialize replay command", exception);
        }
    }
}
