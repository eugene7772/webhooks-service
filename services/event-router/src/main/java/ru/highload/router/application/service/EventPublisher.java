package ru.highload.router.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import ru.highload.router.application.config.EventRouterProperties;
import ru.highload.router.application.exception.PermanentRoutingException;
import ru.highload.router.application.exception.RetryableRoutingException;
import ru.highload.router.application.model.AuditEvent;
import ru.highload.router.application.model.DeadLetterEvent;
import ru.highload.router.application.model.NormalizedEvent;
import ru.highload.router.application.model.RawWebhookEvent;
import ru.highload.router.application.model.RetryWebhookEvent;
import ru.highload.router.infrastructure.kafka.RouterTopicProperties;

import java.util.concurrent.TimeUnit;

@Service
public class EventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final EventRouterProperties properties;
    private final RouterTopicProperties topics;

    public EventPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            EventRouterProperties properties,
            RouterTopicProperties topics
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.topics = topics;
    }

    public void publishTargetEvent(String topic, String key, NormalizedEvent event) {
        sendAndWait(topic, key, toJson(event));
    }

    public void publishAuditEvent(String key, AuditEvent event) {
        sendAndWait(topics.auditEvents(), key, toJson(event));
    }

    public void publishRawEvent(String key, RawWebhookEvent event) {
        sendAndWait(topics.rawWebhooks(), key, toJson(event));
    }

    public void publishRetryEvent(String topic, String key, RetryWebhookEvent event) {
        sendAndWait(topic, key, toJson(event));
    }

    public void publishDeadLetterEvent(String key, DeadLetterEvent event) {
        sendAndWait(topics.routerDlq(), key, toJson(event));
    }

    private void sendAndWait(String topic, String key, String value) {
        try {
            kafkaTemplate.send(topic, key, value)
                    .get(properties.publishTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            throw new RetryableRoutingException("Failed to publish Kafka event to topic " + topic, exception);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new PermanentRoutingException("Failed to serialize Kafka event", exception);
        }
    }
}
