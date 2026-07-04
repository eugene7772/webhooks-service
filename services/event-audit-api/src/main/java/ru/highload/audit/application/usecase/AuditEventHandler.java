package ru.highload.audit.application.usecase;

import io.micrometer.core.instrument.Timer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.highload.audit.application.service.AuditMetrics;
import ru.highload.audit.domain.model.ProcessingStatus;
import ru.highload.audit.infrastructure.kafka.audit.AuditEventMessage;
import ru.highload.audit.infrastructure.persistence.WebhookEventEntity;
import ru.highload.audit.infrastructure.persistence.WebhookEventRepository;
import ru.highload.audit.infrastructure.persistence.WebhookSourceEntity;
import ru.highload.audit.infrastructure.persistence.WebhookSourceRepository;

import java.time.Instant;

@Service
public class AuditEventHandler {

    private final WebhookSourceRepository sourceRepository;
    private final WebhookEventRepository eventRepository;
    private final ObjectMapper objectMapper;
    private final AuditMetrics metrics;

    public AuditEventHandler(
            WebhookSourceRepository sourceRepository,
            WebhookEventRepository eventRepository,
            ObjectMapper objectMapper,
            AuditMetrics metrics
    ) {
        this.sourceRepository = sourceRepository;
        this.eventRepository = eventRepository;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    @Transactional
    public void handle(AuditEventMessage message) {
        Timer.Sample sample = metrics.startTimer();
        try {
            doHandle(message);
            metrics.incrementSaved(message.status());
            metrics.recordSaveDuration(sample, message.status(), "saved");
        } catch (RuntimeException exception) {
            metrics.incrementSaveFailure(message.status(), exception.getClass().getSimpleName());
            metrics.recordSaveDuration(sample, message.status(), "failed");
            throw exception;
        }
    }

    private void doHandle(AuditEventMessage message) {
        WebhookSourceEntity source = sourceRepository.findBySourceKey(message.sourceKey())
                .orElseThrow(() -> new ConfigurationNotFoundException("Webhook source not found: " + message.sourceKey()));

        ProcessingStatus status = ProcessingStatus.valueOf(message.status());
        String metadata = toJson(message.metadata());
        Instant receivedAt = message.occurredAt() == null ? Instant.now() : message.occurredAt();

        WebhookEventEntity event = eventRepository.findBySourceIdAndExternalEventId(source.getId(), message.externalEventId())
                .orElseGet(() -> new WebhookEventEntity(
                        message.eventId(),
                        source,
                        message.externalEventId(),
                        eventType(message),
                        message.correlationId(),
                        null,
                        receivedAt,
                        status,
                        message.schemaVersion(),
                        message.payload(),
                        metadata
                ));

        event.applyStatus(status, receivedAt, eventType(message), message.payload(), metadata);
        eventRepository.save(event);
    }

    private String eventType(AuditEventMessage message) {
        if (message.metadata() == null) {
            return null;
        }
        return message.metadata().get("eventType");
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Failed to serialize audit metadata", exception);
        }
    }
}
