package ru.highload.gateway.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import ru.highload.gateway.application.config.WebhookGatewayProperties;
import ru.highload.gateway.application.model.AuditEvent;
import ru.highload.gateway.application.model.RawWebhookEvent;
import ru.highload.gateway.infrastructure.kafka.config.GatewayTopicProperties;

import java.util.concurrent.TimeUnit;

@Service
public class WebhookEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final GatewayTopicProperties topics;
    private final WebhookGatewayProperties properties;
    private final GatewayMetrics metrics;

    public WebhookEventPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            GatewayTopicProperties topics,
            WebhookGatewayProperties properties,
            GatewayMetrics metrics
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topics = topics;
        this.properties = properties;
        this.metrics = metrics;
    }

    public void publishRawEvent(String key, RawWebhookEvent event) {
        sendAndWait(topics.rawWebhooks(), key, toJson(event));
    }

    public void publishAcceptedAuditEvent(String key, AuditEvent event) {
        sendAndWait(topics.auditEvents(), key, toJson(event));
    }

    private void sendAndWait(String topic, String key, String value) {
        long started = System.nanoTime();
        try {
            kafkaTemplate.send(topic, key, value)
                    .get(properties.publishTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            metrics.incrementKafkaProduceFailure(topic, exception.getClass().getSimpleName());
            throw new IllegalStateException("Failed to publish Kafka event to topic " + topic, exception);
        } finally {
            metrics.recordKafkaPublishDuration(topic, System.nanoTime() - started);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize Kafka event", exception);
        }
    }
}
