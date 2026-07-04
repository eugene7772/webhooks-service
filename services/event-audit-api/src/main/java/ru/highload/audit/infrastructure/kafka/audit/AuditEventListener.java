package ru.highload.audit.infrastructure.kafka.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import ru.highload.audit.application.usecase.AuditEventHandler;

@Component
public class AuditEventListener {

    private static final Logger log = LoggerFactory.getLogger(AuditEventListener.class);

    private final ObjectMapper objectMapper;
    private final AuditEventHandler handler;

    public AuditEventListener(ObjectMapper objectMapper, AuditEventHandler handler) {
        this.objectMapper = objectMapper;
        this.handler = handler;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.audit-events}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void onAuditEvent(String payload) {
        AuditEventMessage message = readMessage(payload);
        putMdc(message);
        try {
            handler.handle(message);
            log.info(
                    "Handled audit event: eventId={}, sourceKey={}, externalEventId={}, status={}",
                    message.eventId(),
                    message.sourceKey(),
                    message.externalEventId(),
                    message.status()
            );
        } finally {
            MDC.clear();
        }
    }

    private void putMdc(AuditEventMessage message) {
        MDC.put("correlationId", message.correlationId());
        MDC.put("eventId", message.eventId().toString());
        MDC.put("sourceKey", message.sourceKey());
        MDC.put("externalEventId", message.externalEventId());
        MDC.put("status", message.status());
    }

    private AuditEventMessage readMessage(String payload) {
        try {
            return objectMapper.readValue(payload, AuditEventMessage.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid audit event payload", exception);
        }
    }
}
